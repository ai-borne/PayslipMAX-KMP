package com.payslipmax.pdfparser.ui.screens.guide

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2LookupViewModel
import com.payslipmax.pdfparser.ui.screens.guide.part2.bank.BankViewModel
import com.payslipmax.pdfparser.ui.screens.guide.preclaim.PreClaimEntry
import com.payslipmax.pdfparser.ui.screens.guide.preclaim.PreClaimViewModel
import org.koin.compose.koinInject

/**
 * The Guide tab's root. Loads the bundle on first open (never at launch), shows loading or an error with retry,
 * and otherwise draws the top of [navState] inline, so the bottom bar stays on both platforms. [navState] is
 * hoisted to `App`, so switching tabs and locking the app keep the user's place. [access] decides whether a card's
 * paid half and the full-text search are open.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GuideTab(
    navState: GuideNavState,
    access: GuideAccess,
    viewModel: GuideViewModel = koinInject(),
    searchViewModel: GuideSearchViewModel = koinInject(),
    platform: GuidePlatform = rememberGuidePlatform(),
    /** The user's notes (M7). The two production entry points pass the Koin one; null means a screen without notes. */
    notesViewModel: GuideNotesViewModel? = null,
    /** Makes one TA/DA worksheet per screen; null while the dark-launch flag is off, which removes every pre-claim entry (see [preClaimFactoryOrNull]). */
    preClaim: (() -> PreClaimViewModel)? = null,
    /** Makes the Learn model; null while the Part II dark-launch flag is off, which removes every Part II entry (see `part2FactoryOrNull`). */
    part2: (() -> Part2LookupViewModel)? = null,
    /** Makes the Orders Bank model, with who may add to it; null with the flag off, like [part2]. */
    part2Bank: (() -> BankViewModel)? = null,
    bankAccess: BankAccess = BankAccess.Locked,
    /** Share on a rule card opens the image preview (plan 25); defaults to the dark-launch flag. */
    imageShareEnabled: Boolean = isGuideImageShareEnabled(),
) {
    LaunchedEffect(viewModel) { viewModel.load() }
    val state by viewModel.uiState.collectAsState()
    when (val current = state) {
        GuideUiState.Loading -> GuideLoading()
        is GuideUiState.Failed -> GuideLoadFailed(onRetry = viewModel::retry)
        is GuideUiState.Ready -> {
            // A stack restored before the bundle loaded is checked here, once the ids can be.
            LaunchedEffect(current.bundle) {
                navState.retainKnown(current.bundle)
                // A pin for a card an app update removed is dropped here, once the bundle can say which ids exist.
                viewModel.pins.retainKnown { current.index.card(it) != null }
            }
            // Android back pops the Guide stack before it leaves the tab; at Guide Home it stays disabled.
            @Suppress("DEPRECATION")
            BackHandler(enabled = navState.canPop) { navState.pop() }
            GuideDestinationContent(navState, current, access, viewModel, searchViewModel, platform, notesViewModel, rememberPreClaimHost(preClaim, access, navState), rememberPart2Host(part2, part2Bank, bankAccess, current.bundle, navState), imageShareEnabled)
        }
    }
}

@Composable
private fun GuideDestinationContent(
    navState: GuideNavState,
    ready: GuideUiState.Ready,
    access: GuideAccess,
    viewModel: GuideViewModel,
    searchViewModel: GuideSearchViewModel,
    platform: GuidePlatform,
    notes: GuideNotesViewModel?,
    preClaim: PreClaimHost,
    part2: Part2Host,
    imageShareEnabled: Boolean,
) {
    val onBack: () -> Unit = { navState.pop() }
    when (val destination = navState.current) {
        GuideDestination.Home -> GuideHomeRoute(navState, ready, access, viewModel, searchViewModel, notes, preClaim.entry, part2)
        is GuideDestination.Area ->
            viewModel.area(destination.areaId)?.let { area ->
                GuideAreaScreen(area, onBack, onOpenCase = { navState.push(GuideDestination.Case(it)) }, rememberGuideListState(navState))
            } ?: GuideLoading()
        is GuideDestination.Case -> GuideFeedRoute(navState, destination, viewModel, rememberNotedCards(notes, access))
        is GuideDestination.Card -> GuideCardLevel(navState, destination, access, viewModel, platform, notes, preClaim.entry, imageShareEnabled)
        is GuideDestination.PreClaim -> GuidePreClaimLevel(navState, access, platform, preClaim, rememberGuideListState(navState))
        is Part2Destination -> Part2LevelWithNotices(navState, part2, rememberGuideListState(navState))
        GuideDestination.Search -> GuideSearchRoute(navState, access, searchViewModel, onBack, rememberNotedCards(notes, access))
        GuideDestination.RemovedNotes -> GuideRemovedNotesRoute(navState, notes, onBack)
        GuideDestination.Changes ->
            viewModel.whatsNew()?.let { content ->
                GuideWhatsNewScreen(content, onBack, onOpenCard = { navState.push(GuideDestination.Card(it)) }, rememberGuideListState(navState), viewModel.whatsNewSeen.seenBeforeSession)
            } ?: GuideLoading()
    }
}

@Composable
private fun GuideHomeRoute(
    navState: GuideNavState,
    ready: GuideUiState.Ready,
    access: GuideAccess,
    viewModel: GuideViewModel,
    searchViewModel: GuideSearchViewModel,
    notes: GuideNotesViewModel?,
    preClaimEntry: PreClaimEntry,
    part2: Part2Host,
) {
    val pins by viewModel.pins.pins.collectAsState()
    val noteState = rememberGuideNotesState(notes)
    val part2Status by rememberHubStatus(part2.bank)
    val whatsNewSeen by viewModel.whatsNewSeen.seen.collectAsState()
    val whatsNewDate = viewModel.whatsNewDate()
    GuideHomeScreen(
        ready.areas,
        // Pins are a paid feature: a locked user sees no section, and the stored pins wait for an unlock.
        pinned = if (access.isUnlocked) viewModel.pinnedRows(pins.newestFirst) else emptyList(),
        onOpenPinned = { navState.push(GuideDestination.Card(it)) },
        onOpenArea = { navState.push(GuideDestination.Area(it)) },
        whatsNewDate = whatsNewDate,
        // Opening the change log counts as seeing it, as does dismissing the banner; a newer entry shows the banner again.
        onOpenWhatsNew = {
            whatsNewDate?.let(viewModel.whatsNewSeen::markSeen)
            navState.push(GuideDestination.Changes)
        },
        whatsNewIsNew = whatsNewDate != null && GuideWhatsNewSeenModel.isNewerThan(whatsNewDate, whatsNewSeen),
        whatsNewCount = viewModel.whatsNewCount(),
        onDismissWhatsNew = { whatsNewDate?.let(viewModel.whatsNewSeen::markSeen) },
        // Notes are the user's own and free for everyone, so these two lines show whatever the entitlement.
        notes = GuideHomeNotes(noteState.unreadable, noteState.removed.size, onOpenRemoved = { navState.push(GuideDestination.RemovedNotes) }),
        notedCards = if (access.isUnlocked) noteState.notedCards else emptySet(),
        preClaim = preClaimEntry,
        onOpenPreClaim = { navState.push(GuideDestination.PreClaim()) },
        part2 = part2.entry,
        part2Status = part2Status,
        onOpenPart2Hub = { part2.openHub(navState) },
        // Each visit to search starts empty; coming back from a card (a pop) does not pass through here.
        onOpenSearch = {
            searchViewModel.clear()
            navState.push(GuideDestination.Search)
        },
    )
}

@Composable
private fun GuideCardLevel(
    navState: GuideNavState,
    destination: GuideDestination.Card,
    access: GuideAccess,
    viewModel: GuideViewModel,
    platform: GuidePlatform,
    notes: GuideNotesViewModel?,
    preClaimEntry: PreClaimEntry,
    imageShareEnabled: Boolean,
) {
    val profile = rememberGuideProfile(viewModel, destination.cardId, access.isUnlocked)
    viewModel.card(destination.cardId, access.isUnlocked, profile)?.let { card ->
        val actions = rememberGuideCardActions(card, viewModel, platform)
        GuideCardScreen(
            card,
            viewModel.crumbs(navState.stack),
            navState::upTo,
            { navState.pop() },
            access.onUnlock,
            rememberGuideListState(navState),
            actions,
            onOpenCard = navState::openCardOrReturn,
            notes = rememberGuideNoteControls(card, notes),
            prepareClaim = rememberPrepareClaim(navState, viewModel, card.id, preClaimEntry),
            imageShare = rememberGuideImageShareOffer(card, platform, imageShareEnabled),
        )
    } ?: GuideLoading()
}

@Composable
private fun GuideSearchRoute(
    navState: GuideNavState,
    access: GuideAccess,
    searchViewModel: GuideSearchViewModel,
    onBack: () -> Unit,
    notedCards: Set<String>,
) {
    // Free users search titles and rule numbers only; the model starts locked, so this can only widen the search.
    LaunchedEffect(access.isUnlocked) { searchViewModel.setUnlocked(access.isUnlocked) }
    val query by searchViewModel.query.collectAsState()
    val state by searchViewModel.state.collectAsState()
    GuideSearchScreen(
        query = query,
        state = state.visibleTo(access.isUnlocked),
        onQueryChange = searchViewModel::onQueryChange,
        onOpenCard = { navState.push(GuideDestination.Card(it)) },
        onBack = onBack,
        listState = rememberGuideListState(navState),
        notedCards = notedCards,
    )
}

@Composable
private fun GuideRemovedNotesRoute(
    navState: GuideNavState,
    notes: GuideNotesViewModel?,
    onBack: () -> Unit,
) {
    val removed = rememberGuideNotesState(notes).removed
    GuideRemovedNotesScreen(removed, onBack, onDelete = { cardId, onDone -> notes?.delete(cardId, onDone) }, listState = rememberGuideListState(navState))
}

@Composable
private fun GuideFeedRoute(
    navState: GuideNavState,
    destination: GuideDestination.Case,
    viewModel: GuideViewModel,
    notedCards: Set<String>,
) {
    val feed = remember(destination) { viewModel.feed(destination.caseId, destination.facet) } ?: return GuideLoading()
    GuideFeedScreen(
        feed = feed,
        crumbs = viewModel.crumbs(navState.stack),
        onCrumb = navState::upTo,
        onBack = { navState.pop() },
        onSelectFacet = navState::selectFacet,
        onOpenCard = { navState.push(GuideDestination.Card(it)) },
        listState = rememberGuideListState(navState),
        notedCards = notedCards,
    )
}

/**
 * The current level's list position, restored from [navState] (which outlives this tab's composition) and written
 * back as the user scrolls. A new level, or a new facet, starts from its own saved place or the top.
 */
@Composable
private fun rememberGuideListState(navState: GuideNavState): LazyListState {
    val level = navState.stack.lastIndex
    val destination = navState.current
    val listState = remember(level, destination) { navState.currentScroll.let { LazyListState(it.index, it.offset) } }
    LaunchedEffect(listState) {
        snapshotFlow { GuideScroll(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
            .collect { navState.saveScroll(it, level) }
    }
    return listState
}
