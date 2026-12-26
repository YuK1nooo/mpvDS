from pathlib import Path
path = Path(__file__).resolve().parents[1] / 'app/src/main'
sources = (path/'java/app/gyrolet/mpvrx/ui/player')
host = ''.join(f.read_text(encoding='utf8') for f in sources.glob('Duo*.kt'))
assert 'activity.dispatchKeyEvent(' not in host, 'stick/key re-enters activity input pipeline'
assert 'repeatMove' not in host, 'timer can outlive focus'
assert 'DuoVideoActivity' not in (path/'AndroidManifest.xml').read_text(encoding='utf8')
assert 'bindSurface(' not in host and 'setLaunchDisplayId' not in host
assert 'Presentation(' in host
print('PASS: isolated bottom input and original video owner')
pager=(sources.parent/'utils/NavigationPager.kt').read_text(encoding='utf8')
guard=pager.split('if (duo) {')[1].split('} else if (television)')[0]
assert 'onEnter' in guard and 'cancelFocusChange()' in guard
for direction in ('Up','Down','Left','Right'):
    assert 'FocusDirection.'+direction in guard.split('onExit =')[1]
main=(sources.parents[1]/'MainActivity.kt').read_text(encoding='utf8')
player=(sources/'PlayerActivity.kt').read_text(encoding='utf8')
assert 'browserSpan.configure(sideColor, browsing = !usePreviewStage, lowerDeck = true)' in main
assert 'DuoUpperStageScreen(' in main and 'browserSpan.topView(it)' in main
assert 'DuoMusicUpperScreen()' in main
assert 'duoSpan.inDuoLowerDeck' in (sources/'controls/AudioPlayerControls.kt').read_text(encoding='utf8')
sheet = (sources/'InAppMusicPlayer.kt').read_text(encoding='utf8')
assert 'val inDuoDeck = duoSpan?.inDuoLowerDeck == true' in sheet
assert 'val inDuo = duoSpan?.inDuoLowerDeck == true' in sheet
assert 'state.lowerHeight = if (inDuoDeck)' in sheet
assert 'translationY = (size.height - duoSplitPx)' in sheet
print('PASS: preview, classic span and independent music controls')
for snippet in ('musicSpan.configure(tint, music)', 'musicSpan.topView(it)', 'musicSpan.BrowserConfiguration', 'browserSpan = musicSpan', 'else app.gyrolet.mpvrx.ui.player.controls.DuoConsole'):
    assert snippet in player
print('PASS source checks: 4 focus directions, music span in both activities, video console')
panel=(sources/'DuoPresentation.kt').read_text(encoding='utf8')
browser=sources.parent/'browser'
mainScreen=(browser/'MainScreen.kt').read_text(encoding='utf8')
assert '.focusGroup()' in guard.split('onExit =')[1].split('.focusRestorer()')[0]
assert mainScreen.count('.skipDuoFocus()') >= 2 and '|| musicExpanded' in mainScreen
assert 'skipDuoFocus(!isInSelectionMode)' in (browser/'components/BrowserTopBar.kt').read_text(encoding='utf8')
assert 'DuoShortcut(DuoKey.SELECT)' in (browser/'music/MusicSourceDropdown.kt').read_text(encoding='utf8')
assert 'root.removeCallbacks(repeatDirection)' in panel and 'clearHeldInput()' in panel.split('fun suspendInput()')[1].split('override fun')[0]
for code in ('BUTTON_SELECT','BUTTON_START','BUTTON_L2','BUTTON_R2','BUTTON_X','BUTTON_Y','AXIS_LTRIGGER','AXIS_BRAKE','AXIS_RTRIGGER','AXIS_GAS'):
    assert code in panel
print('PASS source checks: navigation exclusions, restore group, repeat cleanup and dual trigger inputs')
shortcuts = (sources/'DuoShortcuts.kt').read_text(encoding='utf8')
assert 'skipDuoFocus().focusProperties { canFocus = false }' in shortcuts
assert 'content(Modifier.fillMaxWidth().weight(1f))' in shortcuts
assert 'if (showHints) DuoHints(input, Modifier)' in shortcuts
assert 'DuoHints(' not in mainScreen
assert main.index('DuoBrowserLayout(typedBackstack') < main.index('ScreenNavDisplay(') < main.index('MiniPlayer(')
buttons = 0
for file in browser.rglob('*.kt'):
    code=file.read_text(encoding='utf8')
    for block in code.split('ToggleFloatingActionButton(')[1:]:
        assert '.duoTouchOnly()' in block.split('checked =')[0],file
        buttons+=1
assert buttons == 8
for name in ['cards/FolderCard.kt','cards/VideoCard.kt','music/MusicLibraryContent.kt','profile/ProfileScreen.kt']:
    assert '.duoItem(' in (browser/name).read_text(encoding='utf8')
assert 'cursor.handle(key)' in panel and 'cursor.clear()' in panel
print('PASS source checks: 8 touch-only toggles, home/music/profile targets and shared bottom clearance')
cursor=(sources/'DuoBrowserCursor.kt').read_text(encoding='utf8')
refresh=(sources.parents[1]/'presentation/components/pullrefresh/PullRefreshBox.kt').read_text(encoding='utf8')
assert 'bringIntoView' not in cursor and 'pane.state.scrollBy' in cursor
assert 'cursor?.navigating != true' in refresh
assert '0xFF73E7FF' not in cursor and 'DuoFocusColor' in cursor
assert 'cursor?.selected != null' in (sources/'controls/components/TvFocus.kt').read_text(encoding='utf8')
assert 'repeated && key != repeating' in panel
assert 'duoScroll(listState)' in (browser/'profile/ProfileScreen.kt').read_text(encoding='utf8')
assert (browser/'music/MusicLibraryContent.kt').read_text(encoding='utf8').count('.duoScroll(')==8
assert (sources.parent/'preferences/WatchStatsScreen.kt').read_text(encoding='utf8').count('.duoItem(')==2
print('PASS source checks: bounded scroll, refresh exclusion, single focus ring and profile stats')
overlay = cursor.split('internal fun DuoCursorOverlay(')[1]
span = (sources/'DuoBrowserSpan.kt').read_text(encoding='utf8')
music = (browser/'music/MusicLibraryContent.kt').read_text(encoding='utf8')
assert main.count('DuoCursorOverlay(') == 1
assert main.index('ScreenNavDisplay(') < main.index('DuoCursorOverlay(') < main.index('MiniPlayer(')
assert 'val item = cursor.selected' in overlay and 'val item = selected ?: return true' in cursor
assert 'item?.visibleBounds' in overlay and 'val rect' in overlay
assert 'LaunchedEffect(span, item, rect, origin)' in overlay
assert 'select(next)' in cursor and 'select(adjacent)' in cursor and 'let(item::positioned)' in cursor
assert 'drawWithContent' not in cursor
assert music.count('.duoItem(onClick') == 8
assert (sources/'controls/DuoUpperStageScreen.kt').exists()
assert (sources/'DuoUpperStageBridge.kt').exists()
assert 'DuoUpperStageScreen(' in main and 'DuoUpperStageBridge.' in cursor
for view in ('upper','lower'):
    assert view+'?.postInvalidateOnAnimation()' in span.split('fun invalidateCursor()')[1].split('fun configure')[0]
print('PASS source checks: 8 music item paths, shared cursor for overlay and A, both displays invalidated on selection and bounds changes')

# v0.2.1 stage/route/UI handoff assertions
policy = (sources/'DuoPolicy.kt').read_text(encoding='utf8')
assert 'fun resolveDuoRouteFallback(' in policy and 'fun resolveDuoStagePageActive(' in policy and 'fun shouldAutoFocusFirstItem(' in policy
assert 'data class DuoRouteFallbackMeta(' in policy
bridge = (sources/'DuoUpperStageBridge.kt').read_text(encoding='utf8')
assert 'var stageScopeKey' in bridge and 'fun onPageScopeChanged(' in bridge and 'lastDisplayedBitmap' in bridge
assert 'clearStage' in cursor and 'preferAutoFocus' in cursor
assert 'internal val LocalDuoStagePageActive = compositionLocalOf { true }' in pager
assert 'LocalDuoStagePageActive provides stageActive' in pager and 'resolveDuoStagePageActive(' in pager
for screen_path in (
    browser/'folderlist/FolderListScreen.kt',
    browser/'music/MusicLibraryContent.kt',
    browser/'profile/ProfileScreen.kt',
    browser/'playlist/PlaylistScreen.kt',
):
    code = screen_path.read_text(encoding='utf8')
    assert 'LocalDuoStagePageActive' in code and 'DuoUpperStageBridge.onPageScopeChanged(' in code, screen_path
assert 'resolveDuoRouteFallback(' in main and 'DuoUpperStageBridge.onPageScopeChanged(' in main
thumbnail = (sources/'../../domain/thumbnail/ThumbnailRepository.kt').resolve().read_text(encoding='utf8')
assert 'fun peekAnyThumbnailFromMemory(' in thumbnail and 'latestMemoryKeyByPath' in thumbnail
upper = (sources/'controls/DuoUpperStageScreen.kt').read_text(encoding='utf8')
assert 'peekAnyThumbnailFromMemory(' in upper
music_screen = (sources/'controls/DuoMusicUpperScreen.kt').read_text(encoding='utf8')
assert 'opaqueSlide: Boolean = false' in music_screen and 'opaqueSlide' in music_screen
assert 'opaqueSlide = true' in main
assert 'remember(duoTrackKey, duoMusicVisible)' in (sources/'controls/AudioPlayerControls.kt').read_text(encoding='utf8')
print('PASS source checks: v0.2.1 stage scope, route fallback, auto focus, opaque slide, memory peek and track sequence')

# v0.2.2 stage animation and pager/focus handoff assertions
assert 'isPagerScrolling' in cursor and 'activePagerScrolls' in cursor
assert 'cachedPalette' in bridge and 'pendingEmptyScope' in bridge
assert 'AnimatedContent' in upper and 'stageBitmapsById' in upper
assert 'hasCachedPalette' in policy and '80L' in policy
assert 'pagerScrolling' in pager and 'activePagerScrolls' in pager
print('PASS source checks: v0.2.2 palette cache, pager scroll focus guard, pending empty scope and sequential content transition')

# v0.2.3 stage bitmap cache, pager scroll handoff, scope memory and entry gating assertions
assert 'cachedBitmap' in bridge and 'pagerScrolling' in bridge and 'fun rememberBitmap(' in bridge
for screen_path in (
    browser/'folderlist/FolderListScreen.kt',
    browser/'music/MusicLibraryContent.kt',
):
    assert 'LocalDuoEntryActive' in screen_path.read_text(encoding='utf8'), screen_path
for screen_path in (
    browser/'videolist/VideoListScreen.kt',
    browser/'playlist/PlaylistDetailScreen.kt',
):
    assert 'onPageScopeChanged' in screen_path.read_text(encoding='utf8'), screen_path
assert 'shouldStartEmptyStageFallback(' in policy and 'shouldStartEmptyStageFallback(' in upper
print('PASS source checks: v0.2.3 bitmap cache, pager scroll handoff, entry gating and page scope restore')

# v0.2.5 light/dark stage theme, hidden upper status bar, folder representative cover and profile dashboard assertions
assert 'duoStageToneBounds(' in policy and 'shouldShowDuoProfileDashboard(' in policy
assert 'applyDuoUpperSystemBars(' in main and 'Type.statusBars()' in main
assert 'folderBucketId' in bridge and 'DuoProfileSummary' in bridge
assert 'folderBucketId' in (browser/'cards/FolderCard.kt').read_text(encoding='utf8')
assert 'profileSummary' in (browser/'profile/ProfileScreen.kt').read_text(encoding='utf8')
assert 'PROFILE_DASHBOARD' in upper and 'duoStageToneBounds(' in upper and 'folderBucketId' in upper
print('PASS source checks: v0.2.5 light/dark stage theme, hidden upper status bar, folder representative cover and profile dashboard')

# v0.2.6 uncapped right-stick seek, reusable preview decoder, HD thumbnails and semantic stage theme
assert 'resolveVideoThumbnailTier(' in policy
duo_input = (sources / 'DuoInput.kt').read_text(encoding='utf8')
assert 'duoRightStickSeekStep(' in duo_input
assert 'formatDuoSeekStamp(' in duo_input and 'formatDuoSeekDelta(' in duo_input
duo_console = (sources / 'controls/DuoConsole.kt').read_text(encoding='utf8')
assert 'vm.seekFromScrub(' in duo_console and 'vm.seekTo(' not in duo_console
duo_preview = (sources / 'controls/DuoVideoUpperPreview.kt').read_text(encoding='utf8')
assert 'DuoSeekPreviewDecoder' in duo_preview and 'limitedParallelism(1)' in duo_preview
assert '0xFFD0BCFF' not in duo_preview
thumbnail_source = (sources / '../../domain/thumbnail/ThumbnailRepository.kt').resolve().read_text(encoding='utf8')
assert 'video-thumb-v3|' in thumbnail_source and 'resolveVideoThumbnailTier(' in thumbnail_source
assert 'duoArtworkTarget(' in upper and 'onSizeChanged { squarePixels' in upper
assert 'onSizeChanged { widePixels' in upper and 'minHdDim' not in upper
assert '1280' in policy and '0xFFD0BCFF' not in upper and '0xFF161322' not in upper
assert 'formatDuoSeekStamp(' in (sources / 'controls/AudioPlayerControls.kt').read_text(encoding='utf8')
print('PASS source checks: v0.2.6 uncapped right-stick seek, preview decoder reuse, HD thumbnail tiers and semantic stage theme')

# v0.2.7 flicker-free gradient + radial glow upper stage background assertions
assert 'Crossfade(' not in upper and '.blur(' not in upper
assert 'Brush.radialGradient(' in upper and 'FastOutSlowInEasing' in upper
print('PASS source checks: v0.2.7 flicker-free gradient and radial glow upper stage background')

# v0.2.8 same-item cover upgrade, layout exit memory, smooth video reveal and external-launch DuoHost open/exit sync
assert 'data class StageCoverFrame(' in upper and 'initialState.itemId == targetState.itemId' in upper
assert 'lastSquareItem' in upper and 'lastWideItem' in upper
assert 'fun setVideoPresentationCoverVisible(' in player and 'animateHide = duoActive' in player
duo_host_src = (sources / 'DuoHost.kt').read_text(encoding='utf8')
assert 'showRetryDelaysMs' in duo_host_src and 'isAttachedToWindow' in duo_host_src and 'hasActiveTransition(' in duo_host_src
assert 'canRevealBrowser(' in duo_host_src and 'expectBrowserReturn: Boolean = true' in duo_host_src
assert 'expectBrowserReturn = !isTaskRoot' in player
assert 'refreshDuo()' in player.split('override fun onWindowFocusChanged(')[1].split('if (!mpvInitialized) return')[0]
print('PASS source checks: v0.2.8 cover upgrade fade, exit layout memory, smooth video reveal and external-launch duo open/exit sync')

# v0.2.9 Phase 1 unified controls, console dedup, music header debounce, Dual Screen preferences and tab-switch sync
assert 'DuoKey.TAB_LEFT || key == DuoKey.TAB_RIGHT' in duo_input and 'DuoMusicAction.TOGGLE_MORE' in duo_input
assert 'fun wrapPage(' in duo_input
duo_zh = (path / 'res/values-zh-rCN/duo_strings.xml').read_text(encoding='utf8')
for line in ('LB/RB 切集', 'LT/RT 切栏', 'SELECT 更多', 'X 喜欢', 'Y 队列'):
    assert line in duo_zh, line
assert 'vm.takeSnapshot(' in duo_console and all(('DuoR.string.duo_' + k) in duo_console for k in ('ratio','snap','tools'))
assert 'displayedStatusText' in music_screen and 'delay(350L)' in music_screen
assert 'pendingPage: Int? = null' in policy and 'pendingPage: Int? = null' in pager
assert 'state.settledPage != pendingPage' in pager
assert 'wrapPage(' in mainScreen and 'pendingPage =' in mainScreen
assert 'stageActive && !cursor.isPagerScrolling && cursor.selected === item' in cursor
prefs = sources.parent / 'preferences'
assert (prefs / 'DuoPreferencesScreen.kt').exists()
assert 'DuoPreferencesScreen' in (prefs / 'PreferencesScreen.kt').read_text(encoding='utf8')
player_prefs = (prefs / 'PlayerPreferencesScreen.kt').read_text(encoding='utf8')
assert 'Thor 双屏模式' not in player_prefs and 'duoBrowseLayout' not in player_prefs and 'duoRightStickMode' not in player_prefs
print('PASS source checks: v0.2.9-phase1 unified controls, console dedup, music header debounce, Dual Screen preferences and tab-switch sync')

# v0.2.9-phase2 mpvDS branding and optically-centered multi-theme vector icons
assert '"mpvDS"' in bridge
for icon_name in (
    'ic_launcher_solid_purple_foreground.xml',
    'ic_launcher_purple_foreground.xml',
    'ic_launcher_white_foreground.xml',
    'ic_launcher_black_foreground.xml',
    'ic_splash_logo.xml',
    'ic_launcher_monochrome.xml',
    'ic_launcher_purple_monochrome.xml',
    'ic_launcher_solid_purple_monochrome.xml',
):
    icon_src = (path / 'res/drawable' / icon_name).read_text(encoding='utf8')
    assert icon_src.count('M0 134V60') == 2 and 'logo_sup2' not in icon_src, icon_name
print('PASS source checks: v0.2.9-phase2 mpvDS branding and 8 multi-theme vector icons')

# v0.2.10 Home all-view-mode stage scope hoisting & animated mpvDS splash hold/fade
folder_list_src = (browser / 'folderlist/FolderListScreen.kt').read_text(encoding='utf8')
assert 'main:home:${folderViewMode.name}' in folder_list_src
assert folder_list_src.count('DuoUpperStageBridge.onPageScopeChanged(') == 1
assert 'setKeepOnScreenCondition' in main and 'setOnExitAnimationListener' in main
for splash_name in (
    'ic_splash_solid_purple_foreground.xml',
    'ic_splash_purple_foreground.xml',
    'ic_splash_white_animated.xml',
    'ic_splash_black_animated.xml',
):
    splash_src = (path / 'res/drawable' / splash_name).read_text(encoding='utf8')
    assert 'logo_main' in splash_src and 'logo_tip' in splash_src and 'logo_sup2' not in splash_src and 'M0 134V60' in splash_src, splash_name
print('PASS source checks: v0.2.10 all-mode Home stage sync and animated mpvDS splash')

# v0.2.11 synchronized dual-screen launch splash, silent tab pre-seeding and stage-display hint gating
launch_splash = (sources / 'controls/DuoLaunchSplash.kt').read_text(encoding='utf8')
for asset in ('mpvds_lockup', 'tv_banner_solid_purple'):
    brand = (path / 'res/drawable' / (asset + '.xml')).read_text(encoding='utf8')
    assert brand.count('M0 134V60') == 2 and brand.count('evenOdd') == 5, asset
assert 'R.drawable.mpvds_lockup' in launch_splash and 'R.drawable.mpvds_mark' in launch_splash
assert 'DUAL-SCREEN MEDIA PLAYER' in launch_splash and 'DuoUpperLaunchSplash' in launch_splash and 'DuoLowerLaunchSplash' in launch_splash
assert 'DuoUpperLaunchSplash(' in main and 'DuoLowerLaunchSplash(' in main and 'DuoLaunchSplashDriver(' in main
assert 'fun seedScopeIfEmpty(' in bridge
assert 'var preferAutoFocus: Boolean = true' in cursor
assert 'duoWarmupAllTabs' in mainScreen
assert 'shouldRunTabWarmup(' in mainScreen and 'selectWarmupPage(' in mainScreen and 'warmupTargetPage' in mainScreen
assert 'warmupTargetPage = if (duoWarmupAllTabs) null else warmupTargetPage' in mainScreen
assert 'warmupTargetPage: Int? = null' in pager and 'suppressWarmupContent' in pager
assert 'seedScopeIfEmpty(' in music and 'seedScopeIfEmpty(' in (browser / 'profile/ProfileScreen.kt').read_text(encoding='utf8')
assert 'LocalDuoStagePageActive.current' in shortcuts
print('PASS source checks: v0.2.11 synchronized dual-screen launch splash, tab pre-seeding and instant hint bar')

# v0.2.12 seamless pure-black OS splash handoff (Plan A)
assert (path / 'res/drawable/ic_splash_empty.xml').exists()
assert '#000000' in (path / 'res/values-night/colors.xml').read_text(encoding='utf8')
assert '@drawable/ic_splash_empty' in (path / 'res/values/splash.xml').read_text(encoding='utf8')
assert '@drawable/ic_splash_empty' in (path / 'res/values/splash_app_icon.xml').read_text(encoding='utf8')
assert 'markSystemSplashExited' in launch_splash and 'systemSplashExited' in launch_splash
assert 'markSystemSplashExited()' in main
print('PASS source checks: v0.2.12 seamless pure-black OS splash handoff (Plan A)')

# Dual-screen translation resources must stay paired across locales.
import re
import xml.etree.ElementTree as ET
def translated_values(folder):
    return {(e.tag, e.get('name')): e for f in (path/'res'/folder).glob('*.xml')
            for e in ET.parse(f).getroot() if e.tag in ('string', 'plurals') and e.get('translatable') != 'false'}
english = translated_values('values')
chinese = translated_values('values-zh-rCN')
assert not english.keys() - chinese.keys(), english.keys() - chinese.keys()
for key, node in english.items():
    if not key[1].startswith('duo_'):
        continue
    assert not re.search('[一-龥]', ''.join(node.itertext())), key
    def placeholders(element):
        return sorted(set(re.findall(r'%[0-9]+[$][sd]', ''.join(element.itertext()))))
    assert placeholders(node) == placeholders(chinese[key]), key
    if key[0] == 'plurals':
        assert node.find("item[@quantity='one']") is not None and chinese[key].find("item[@quantity='other']") is not None
assert 'PrimaryTabRow(' in music and 'PrimaryScrollableTabRow(' in music and 'maxWidth >= needed' in music
print('PASS centered music tabs, locale fallback coverage and Duo format arguments')


# v0.2.18 – real event collectors, display-only cover fallback and lower-screen links.
def source218(rel):
    return (sources.parent / rel).read_text(encoding='utf8')

fs = source218('browser/filesystem/FileSystemBrowserViewModel.kt')
screen = source218('browser/filesystem/FileSystemBrowserScreen.kt')
seq = source218('browser/filesystem/DirectoryLoadSequence.kt')
video = source218('browser/videolist/VideoListViewModel.kt')
assert 'conflate().collect' in seq and 'delay(750L)' in seq
assert 'MediaLibraryEvents.changes.collectDirectoryChanges' in fs and 'currentListingReady?.await()' in fs
assert 'collectDirectoryChanges' in video and 'loadVideosJob?.join()' in video
assert fs.index('loadSeq.begin()') < fs.index('directoryLoadJob?.cancel()')
assert 'loadSeq.finish(seq)' in fs and 'ready.complete(Unit)' in fs.split('loadSeq.finish(seq)')[1]
assert fs.count('getStorageRoots(') == 1 and fs.count('loadCurrentDirectory(forceFileSystemCheck = true)') == 2
assert 'isActiveBrowserPage && !isLoading && currentPath != viewModel.storageRootsMarker' in screen
mb = source218('player/DuoMusicBridge.kt')
switch = mb.split('fun nextSequence(')[1].split('return next')[0]
assert 'bgPrimary = null' not in switch and 'bgSecondary = null' not in switch
assert 'transitionArtwork = if (active)' in switch and 'artwork = null' in switch and 'artworkTrackId = null' in switch
assert 'artworkPending = artworkTransitionPending' in mb and 'LruCache<String, Pair<Color, Color>>(32)' in mb
audio218 = source218('player/controls/AudioPlayerControls.kt')
assert all(token in audio218 for token in ('remaining(220L)', 'remaining(350L)', 'bridge.finishArtworkTransition(', 'bridge.backgroundCache.get('))
upper218 = source218('player/controls/DuoMusicUpperScreen.kt')
assert upper218.count('by animateColorAsState(') >= 2 and '?: DuoMusicBridge.transitionArtwork' in upper218
assert 'LocalUriHandler provides hostUriHandler' in source218('player/DuoPresentation.kt')
hall = source218('preferences/HallOfFameScreen.kt')
assert '.duoScroll(gridState)' in hall and hall.count('.tvFocusHighlight(') >= 9
assert '.duoTouchOnly()' in hall and 'R.string.no_app_for_action' in hall
print('PASS v0.2.18 directory events, music transitions and Hall of Fame wiring')

# v0.3.0: keep native updates and visible effects independent from hidden polling.
vm030 = source218('player/PlayerViewModel.kt')
lid030 = source218('player/MusicLid.kt')
assert 'pair.first().host === pair.last().host' in lid030 and 'pair.none { it.visible }' in lid030
assert 'MusicLid.window(token, host, musicSide, null)' in source218('player/LidAudioVisibility.kt')
assert all(token in vm030 for token in (
    'if (mayIdleMusicTimeline())', 'awaitMusicTimeline()', 'current.generation == session.generation',
    'request == scrubSerial.get()', 'PlaybackSession.propInt["time-pos"].collect',
    'PlaybackSession.getPropertyDouble("time-pos")?.let(::publishPrecisePosition)',
    'skipSegmentsSnapshot.isNotEmpty()', 'musicStickPreview.value', 'sync.isConnected',
    'seekBarVisibleForPolling || controlsVisibleForPolling -> 100L',
))
assert 'duoDeck = isDuoLowerDeck' in audio218 and 'waveVisible = audioWavySeekbar && !isLyricsFullscreen' in audio218
assert 'localVisualizerConsumer || upperVisualizerConsumer' in audio218
assert 'kotlinx.coroutines.delay(180L)' in audio218 and 'DuoMusicBridge.upperVisualizerRequested' in audio218
events030 = fs.split('PlaybackStateEvents.changes', 1)[1].split('// Apply sorting', 1)[0]
assert events030.index('DirectoryPlaybackIndex.classify') < events030.index('.conflate()') < events030.index('applyPlaybackState(items)')
assert 'collectLatest' not in events030 and 'videoPlaybackIdentifiers(video)' in fs
assert 'playbackIndex = DirectoryPlaybackIndex(items, keys)' in fs and 'index.listing !== items' in seq
print('PASS v0.3.0 hidden music polling, capture demand and directory event filtering')

# v0.3.0 browser covers: one source per local file/mode, no resume-driven decoding.
cover = thumbnail_source.split('private suspend fun generateLocalThumbnail(', 1)[1].split('private fun generateEmbeddedArtwork(', 1)[0]
assert 'video-thumb-v4|' in thumbnail_source and 'needsHighResVideo' not in cover
assert 'coverChoices.get(identity)' in cover and 'coverChoices.put(identity, choice)' in cover
assert 'videoCoverTimeUs(duration, percent)' in cover
assert 'CoverChoice(CoverSource.FAST, timeUs)' in cover and 'CoverChoice(CoverSource.RETRIEVER, timeUs)' in cover
assert 'progressFraction' not in cover and 'timeRemaining' not in cover

palette030 = upper.split('LaunchedEffect(stageKey, effectiveBitmap)', 1)[1].split('LaunchedEffect(focusedItem?.id, target, revision)', 1)[0]
assert 'extractLowSatDuoColors(bitmap)' in palette030 and 'fetchFullDelayMs' not in palette030
assert 'if (!item.squareArtwork) delay(plan.paletteDelayMs)' in palette030
assert 'if (rawPalette != null)' in palette030 and 'DuoUpperStageBridge.focusedItem?.id == item.id' in palette030
assert 'thumbnailRepository.cacheRevision.value == revision' in palette030
assert 'delay(plan.fetchFullDelayMs)' in upper and 'DuoR.string.duo_video_resume' in upper
assert 'stageResumeSeconds(it.duration, fraction)' in upper
assert 'DuoVideoPreviewBridge.targetSec' in source218('player/controls/DuoVideoUpperPreview.kt')
print('PASS v0.3.0 shared video cover choices, resume text and independent music tint')
