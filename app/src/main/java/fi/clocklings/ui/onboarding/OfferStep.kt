package fi.clocklings.ui.onboarding

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import fi.clocklings.R
import fi.clocklings.billing.PurchaseStatus
import fi.clocklings.billing.PurchaseUiState
import fi.clocklings.ui.components.ButtonKind
import fi.clocklings.ui.components.FlatPanel
import fi.clocklings.ui.components.Pill
import fi.clocklings.ui.components.SkButton
import fi.clocklings.ui.components.SkIcon
import fi.clocklings.ui.components.SkIcons
import fi.clocklings.ui.components.WordSafeText
import fi.clocklings.ui.parent.AdultGate
import fi.clocklings.ui.parent.message
import fi.clocklings.ui.theme.SkColors
import fi.clocklings.ui.theme.SkDimens
import fi.clocklings.ui.theme.SkShapes
import fi.clocklings.ui.theme.SkType
import kotlin.random.Random

/**
 * A4: the free and full versions. Start free is the primary action. Unlocking goes through the
 * adult check and then straight to the Play purchase; a purchase started here continues by itself.
 */
@Composable
internal fun OfferStep(
    purchase: PurchaseUiState,
    onStartFree: () -> Unit,
    onBuy: () -> Unit,
    onRetry: () -> Unit = {},
    gateNextInt: (Int, Int) -> Int = Random.Default::nextInt,
) {
    var gate by rememberSaveable { mutableStateOf(false) }
    // A failure from the startup store check is not news to an adult who has not tried to buy yet.
    var attempted by rememberSaveable { mutableStateOf(false) }
    // A purchase started here moves on; ownership that Play restores waits for Continue.
    val continueAfterPurchase by rememberUpdatedState(onStartFree)
    LaunchedEffect(purchase.fullAccess) {
        if (purchase.fullAccess && attempted) continueAfterPurchase()
    }
    AdultStepScaffold(
        stepNumber = 4,
        title = stringResource(R.string.onboarding_offer_title),
        onSkip = null,
        actions = { if (!gate) OfferActions(purchase, onStartFree) { gate = true } },
    ) {
        when {
            gate -> {
                AdultGate(
                    onContinue = {
                        gate = false
                        attempted = true
                        onBuy()
                    },
                    onCancel = { gate = false },
                    nextInt = gateNextInt,
                    // While Play is busy a purchase cannot launch; the gate waits instead of closing.
                    enabled = purchase.canPurchase && !purchase.busy,
                )
            }

            purchase.fullAccess -> {
                Text(stringResource(R.string.purchase_owned), style = SkType.Body)
            }

            else -> {
                PurchaseStatusNote(purchase.status, attempted, onRetry)
                FreeTier()
                FullTier(purchase.localizedPrice)
                Text(stringResource(R.string.onboarding_offer_note), style = SkType.SmallSoft)
            }
        }
    }
}

/** Start free always works; unlocking is offered only while Play can sell the product. */
@Composable
private fun OfferActions(
    purchase: PurchaseUiState,
    onStartFree: () -> Unit,
    onUnlock: () -> Unit,
) {
    if (purchase.fullAccess) {
        PrimaryAction(stringResource(R.string.onboarding_continue), onStartFree)
        return
    }
    PrimaryAction(stringResource(R.string.onboarding_start_free), onStartFree)
    val pending = purchase.status == PurchaseStatus.PENDING
    val price = purchase.localizedPrice?.takeIf { !pending && (purchase.canPurchase || purchase.busy) }
    if (price != null) {
        SkButton(
            // A non-breaking space keeps the amount and its currency on one line at large text sizes.
            stringResource(R.string.onboarding_unlock, price.replace(' ', '\u00A0')),
            onUnlock,
            Modifier.fillMaxWidth(),
            kind = ButtonKind.SECONDARY,
            enabled = purchase.canPurchase && !purchase.busy,
        )
    }
}

@Composable
private fun PurchaseStatusNote(
    status: PurchaseStatus,
    attempted: Boolean,
    onRetry: () -> Unit,
) {
    val failed = status == PurchaseStatus.FAILED
    val shown = status == PurchaseStatus.PENDING || (attempted && (failed || status == PurchaseStatus.CANCELLED))
    if (!shown) return
    FlatPanel(color = if (failed) SkColors.DangerContainer else SkColors.SurfaceContainer) {
        Text(
            stringResource(status.message()),
            style = SkType.Body,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (failed) {
            SkButton(
                stringResource(R.string.purchase_retry),
                onRetry,
                Modifier.fillMaxWidth(),
                kind = ButtonKind.SECONDARY,
            )
        }
    }
}

@Composable
private fun FreeTier() {
    FlatPanel {
        TierHeader(stringResource(R.string.onboarding_free_tag), stringResource(R.string.onboarding_free_note))
        TierItem(R.string.onboarding_free_item_1)
        TierItem(R.string.onboarding_free_item_2)
        TierItem(R.string.onboarding_free_item_3)
    }
}

@Composable
private fun FullTier(price: String?) {
    FlatPanel(
        Modifier.border(SkDimens.Border, SkColors.Primary, SkShapes.Card),
        color = SkColors.CompanionSurface,
    ) {
        TierHeader(stringResource(R.string.onboarding_full_name), stringResource(R.string.onboarding_full_note))
        TierItem(R.string.onboarding_full_item_1)
        TierItem(R.string.onboarding_full_item_2)
        TierItem(R.string.onboarding_full_item_3)
        if (price != null) Pill(price, large = true)
    }
}

/** Tier name and its note stacked, so neither is squeezed at large text sizes. */
@Composable
private fun TierHeader(
    name: String,
    note: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SkDimens.GapXS)) {
        WordSafeText(name, SkType.SectionTitle, textAlign = TextAlign.Start)
        Text(note, style = SkType.SmallSoft)
    }
}

@Composable
private fun TierItem(text: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(SkDimens.GapS),
        verticalAlignment = Alignment.Top,
    ) {
        SkIcon(SkIcons.Check, SkDimens.SmallIcon, tint = SkColors.Good)
        Text(stringResource(text), style = SkType.Body)
    }
}
