package id.flufclip.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.playlist.PlaylistInfo

internal enum class ChannelSortOrder(val label: String) {
    LATEST("Latest"),
    POPULAR("Popular"),
    OLDEST("Oldest")
}

internal enum class ChannelAccessFilter(val label: String) {
    ALL("All"),
    MEMBERS_ONLY("Members only"),
    PUBLIC("Public")
}

internal enum class PlaylistSortOrder(val label: String) {
    RECENT("Recently added"),
    NAME("A-Z")
}

internal data class PendingChannel(
    val url: String,
    val name: String? = null,
    val avatarUrl: String? = null,
)

/**
 * State untuk halaman penjelajahan channel dan playlist.
 */
@Stable
internal class BrowseState {
    var channel by mutableStateOf<ChannelPage?>(null)
    var pendingChannel by mutableStateOf<PendingChannel?>(null)
    val isChannelOpen: Boolean get() = channel != null || pendingChannel != null
    var channelTab by mutableStateOf(ChannelTabs.VIDEOS)
    var channelSort by mutableStateOf(ChannelSortOrder.LATEST)
    var channelAccessFilter by mutableStateOf(ChannelAccessFilter.ALL)
    var playlistSort by mutableStateOf(PlaylistSortOrder.RECENT)
    var channelItems by mutableStateOf<List<InfoItem>>(emptyList())
    var channelHomeShelves by mutableStateOf<List<ChannelHomeShelf>>(emptyList())
    var channelPosts by mutableStateOf<List<ChannelPost>>(emptyList())
    var channelPostsNextToken by mutableStateOf<String?>(null)
    var channelSearchActive by mutableStateOf(false)
    var channelSearchQuery by mutableStateOf("")
    var channelSearchSubmitted by mutableStateOf("")
    var channelSearchResults by mutableStateOf<List<InfoItem>>(emptyList())
    var channelSearchLoading by mutableStateOf(false)
    var playlist by mutableStateOf<PlaylistInfo?>(null)
    var playlistItems by mutableStateOf<List<InfoItem>>(emptyList())
    var next by mutableStateOf<Page?>(null)
    var channelContinuationToken by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun startChannelLoading(pending: PendingChannel) {
        playlist = null
        playlistItems = emptyList()
        channel = null
        pendingChannel = pending
        channelHomeShelves = emptyList()
        channelPosts = emptyList()
        channelPostsNextToken = null
        channelSearchActive = false
        channelSearchQuery = ""
        channelSearchSubmitted = ""
        channelSearchResults = emptyList()
        channelSearchLoading = false
        channelSort = ChannelSortOrder.LATEST
        channelAccessFilter = ChannelAccessFilter.ALL
        playlistSort = PlaylistSortOrder.RECENT
        channelTab = ChannelTabs.VIDEOS
        channelItems = emptyList()
        next = null
        channelContinuationToken = null
        error = null
    }

    fun openChannelPage(page: ChannelPage) {
        playlist = null
        playlistItems = emptyList()
        pendingChannel = null
        channel = page
        val shelves = page.uiData?.homeShelves.orEmpty()
        channelHomeShelves = shelves
        channelPosts = emptyList()
        channelPostsNextToken = null
        channelSearchActive = false
        channelSearchQuery = ""
        channelSearchSubmitted = ""
        channelSearchResults = emptyList()
        channelSearchLoading = false
        channelSort = ChannelSortOrder.LATEST
        channelAccessFilter = ChannelAccessFilter.ALL
        playlistSort = PlaylistSortOrder.RECENT
        channelTab = if (shelves.isNotEmpty()) VideoRepository.TAB_HOME else ChannelTabs.VIDEOS
        channelItems = page.videos
        next = null
        channelContinuationToken = null
        error = null
    }

    fun updateChannelPage(updated: ChannelPage) {
        if (channel?.info?.id == updated.info.id) {
            channel = updated
        }
    }

    fun clearChannel() {
        closeChannelSearch()
        channel = null
        pendingChannel = null
    }

    fun submitChannelSearch(query: String, scope: CoroutineScope) {
        val page = channel ?: return
        val clean = query.trim()
        channelSearchQuery = query
        if (clean.isBlank()) {
            channelSearchSubmitted = ""
            channelSearchResults = emptyList()
            channelSearchLoading = false
            return
        }
        channelSearchSubmitted = clean
        channelSearchLoading = true
        error = null
        scope.launch {
            try {
                val results = VideoRepository.searchChannel(page, clean)
                if (channel?.info?.id == page.info.id && channelSearchSubmitted == clean) {
                    channelSearchResults = results
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (channel?.info?.id == page.info.id) error = "Failed to search channel: ${e.message ?: "try again"}"
            } finally {
                if (channel?.info?.id == page.info.id) channelSearchLoading = false
            }
        }
    }

    fun closeChannelSearch() {
        channelSearchActive = false
        channelSearchQuery = ""
        channelSearchSubmitted = ""
        channelSearchResults = emptyList()
        channelSearchLoading = false
    }

    fun loadChannelTab(
        filter: String,
        scope: CoroutineScope,
        pageLoading: Boolean,
        onPageLoading: (Boolean) -> Unit,
        onPageError: (String?) -> Unit
    ) {
        val page = channel ?: return
        if (pageLoading) return
        channelTab = filter
        channelSort = ChannelSortOrder.LATEST
        channelAccessFilter = ChannelAccessFilter.ALL
        channelContinuationToken = null
        onPageError(null)
        if (filter == VideoRepository.TAB_HOME) {
            next = null
            if (channelHomeShelves.isNotEmpty()) return
            val homeParams = page.uiData?.homeTabParams ?: return
            onPageLoading(true)
            scope.launch {
                try {
                    val shelves = HomeFeed.fetchChannelHomeShelves(page.info.id, homeParams)
                    if (channel?.info?.id == page.info.id && channelTab == filter) {
                        channelHomeShelves = shelves
                        error = null
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    onPageError("Failed to load Home: ${e.message ?: "try again"}")
                } finally {
                    onPageLoading(false)
                }
            }
            return
        }
        if (filter == VideoRepository.TAB_POSTS) {
            channelPosts = emptyList()
            channelPostsNextToken = null
            next = null
            onPageLoading(true)
            scope.launch {
                try {
                    val result = VideoRepository.channelPostsPage(page, null)
                    if (channel?.info?.id == page.info.id && channelTab == filter) {
                        channelPosts = result.posts
                        channelPostsNextToken = result.nextToken
                        error = null
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    onPageError("Failed to load posts: ${e.message ?: "try again"}")
                } finally {
                    onPageLoading(false)
                }
            }
            return
        }
        channelItems = emptyList()
        next = null
        onPageLoading(true)
        scope.launch {
            try {
                val result = VideoRepository.channelTabPage(page, filter)
                if (channel?.info?.id == page.info.id && channelTab == filter) {
                    channelItems = result.items
                    next = result.next
                    error = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onPageError("Failed to load tab: ${e.message ?: "try again"}")
            } finally {
                onPageLoading(false)
            }
        }
    }

    fun selectChannelSort(
        order: ChannelSortOrder,
        scope: CoroutineScope,
        pageLoading: Boolean,
        onPageLoading: (Boolean) -> Unit,
        onPageError: (String?) -> Unit
    ) {
        val page = channel ?: return
        val tab = channelTab
        if (tab != ChannelTabs.VIDEOS && tab != ChannelTabs.LIVESTREAMS && tab != ChannelTabs.SHORTS) {
            channelSort = order
            return
        }
        if (pageLoading || (channelSort == order && channelItems.isNotEmpty())) return
        channelSort = order
        channelItems = emptyList()
        next = null
        channelContinuationToken = null
        onPageError(null)
        onPageLoading(true)
        scope.launch {
            try {
                if (order == ChannelSortOrder.LATEST) {
                    val result = VideoRepository.channelTabPage(page, tab)
                    if (channel?.info?.id == page.info.id && channelTab == tab && channelSort == order) {
                        channelItems = result.items
                        next = result.next
                        error = null
                    }
                } else {
                    val tabParams = when (tab) {
                        ChannelTabs.VIDEOS -> page.uiData?.videosTabParams
                        ChannelTabs.SHORTS -> page.uiData?.shortsTabParams
                        ChannelTabs.LIVESTREAMS -> page.uiData?.liveTabParams
                        else -> null
                    }
                    val sorted = HomeFeed.fetchChannelTabSorted(page.info.id, tab, tabParams, order)
                    if (channel?.info?.id == page.info.id && channelTab == tab && channelSort == order) {
                        if (sorted != null) {
                            channelItems = sorted.items
                            channelContinuationToken = sorted.nextToken
                        } else {
                            val fallback = VideoRepository.channelTabPage(page, tab)
                            if (channel?.info?.id == page.info.id && channelTab == tab && channelSort == order) {
                                channelItems = fallback.items
                                next = fallback.next
                            }
                        }
                        error = null
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (channel?.info?.id == page.info.id && channelTab == tab && channelSort == order) {
                    onPageError("Failed to sort videos: ${e.message ?: "try again"}")
                }
            } finally {
                onPageLoading(false)
            }
        }
    }

    fun loadMoreBrowse(scope: CoroutineScope) {
        val currentPlaylist = playlist
        val currentChannel = channel
        val currentTab = channelTab
        val currentSort = channelSort
        if (loading) return
        if (currentPlaylist == null && currentChannel != null && currentTab == VideoRepository.TAB_POSTS) {
            val postToken = channelPostsNextToken ?: return
            loading = true
            error = null
            scope.launch {
                try {
                    val result = VideoRepository.channelPostsPage(currentChannel, postToken)
                    if (channel?.info?.id != currentChannel.info.id || channelTab != currentTab) return@launch
                    val old = channelPosts
                    val merged = (old + result.posts).distinctBy { it.postId }
                    channelPosts = merged
                    channelPostsNextToken = if (merged.size == old.size) null else result.nextToken
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = "Failed to load more posts: ${e.message ?: "try again"}"
                } finally {
                    loading = false
                }
            }
            return
        }
        val sortToken = if (currentPlaylist == null && currentChannel != null) channelContinuationToken else null
        if (sortToken != null && currentChannel != null) {
            loading = true
            error = null
            scope.launch {
                try {
                    val result = HomeFeed.fetchChannelTabContinuation(sortToken, currentChannel.info.id)
                    if (channel?.info?.id != currentChannel.info.id || channelTab != currentTab || channelSort != currentSort) return@launch
                    val old = channelItems
                    val merged = (old + result.items).distinctBy { it.url }
                    channelItems = merged
                    channelContinuationToken = if (merged.size == old.size) null else result.nextToken
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = "Failed to load next page: ${e.message ?: "try again"}"
                } finally {
                    loading = false
                }
            }
            return
        }
        val next = next ?: return
        loading = true; error = null
        scope.launch {
            try {
                val result = if (currentPlaylist != null) VideoRepository.morePlaylist(currentPlaylist.url, next) else if (currentChannel != null) VideoRepository.moreChannelTab(currentChannel, currentTab, next) else return@launch
                if (playlist != currentPlaylist || channel?.info?.id != currentChannel?.info?.id || channelTab != currentTab || channelSort != currentSort) return@launch
                val old = if (currentPlaylist != null) playlistItems else channelItems
                val merged = (old + result.items).distinctBy { it.url }
                if (currentPlaylist != null) playlistItems = merged else channelItems = merged
                this@BrowseState.next = if (merged.size == old.size) null else result.next
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = "Failed to load next page: ${e.message ?: "try again"}" }
            finally { loading = false }
        }
    }
}

