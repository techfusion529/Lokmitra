package com.techfusion.lokmitra.feature.documents

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.design.components.BadgeTone
import com.techfusion.lokmitra.core.design.components.LokMitraCard
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.core.design.theme.IndiaGreen600
import com.techfusion.lokmitra.data.remote.dto.HybridEligibilityReportDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentChecklistResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentReadinessResponseDto

@Composable
fun EligibilitySchemeSelectorCard(
    schemes: List<Pair<String, String>>,
    selectedSchemeId: String?,
    onSelectScheme: (String) -> Unit
) {
    LokMitraCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.elig_check_cta),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            schemes.forEach { (id, label) ->
                FilterChip(
                    selected = selectedSchemeId == id,
                    onClick = { onSelectScheme(id) },
                    label = {
                        Text(
                            text = label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun DocumentReadinessCard(readiness: SchemeDocumentReadinessResponseDto) {
    val total = readiness.requiredDocuments.coerceAtLeast(1)
    val progress = (readiness.verifiedDocuments.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    LokMitraCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.elig_readiness_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            StatusBadge(
                text = stringResource(
                    if (readiness.isReadyForApplication) R.string.elig_ready_badge
                    else R.string.elig_not_ready_badge
                ),
                tone = if (readiness.isReadyForApplication) BadgeTone.VERIFIED else BadgeTone.SAFFRON
            )
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.elig_readiness_progress, readiness.verifiedDocuments, readiness.requiredDocuments),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (readiness.missingDocuments.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            val missingLabels = readiness.missingDocuments.map { type ->
                readiness.items.firstOrNull { it.documentType == type }?.displayName
                    ?: type.replace('_', ' ')
            }
            Text(
                text = stringResource(R.string.elig_missing_docs_label, missingLabels.joinToString(", ")),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun SchemeChecklistCard(
    checklist: SchemeDocumentChecklistResponseDto,
    onSelectDocForUpload: (String) -> Unit
) {
    LokMitraCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.elig_checklist_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            checklist.items.forEach { item ->
                val isDigiLockerVerified = item.status.equals("verified", ignoreCase = true) &&
                    item.source.equals("digilocker", ignoreCase = true)
                val isVerified = item.status.equals("verified", ignoreCase = true)
                val isMismatch = item.status.equals("needs_correction", ignoreCase = true) ||
                    item.status.equals("rejected", ignoreCase = true)
                val isUserVerified = item.status.equals("manual_review", ignoreCase = true) &&
                    item.source.equals("manual_upload", ignoreCase = true)
                val isReview = item.status.equals("manual_review", ignoreCase = true) && !isUserVerified

                val (badgeLabelRes, badgeTone) = when {
                    isDigiLockerVerified -> R.string.digilocker_verified_badge to BadgeTone.VERIFIED
                    isVerified -> R.string.elig_status_verified to BadgeTone.VERIFIED
                    isUserVerified -> R.string.elig_status_verified_by_user to BadgeTone.PRIMARY
                    item.status.equals("rejected", ignoreCase = true) -> R.string.elig_action_reupload to BadgeTone.DANGER
                    item.status.equals("needs_correction", ignoreCase = true) -> R.string.elig_status_needs_correction to BadgeTone.SAFFRON
                    isReview -> R.string.digilocker_status_in_review to BadgeTone.PRIMARY
                    else -> R.string.elig_action_upload to BadgeTone.SAFFRON
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectDocForUpload(item.documentType) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        when {
                            isVerified -> Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = IndiaGreen600,
                                modifier = Modifier.size(20.dp).padding(top = 1.dp)
                            )
                            isUserVerified -> Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp).padding(top = 1.dp)
                            )
                            isMismatch -> Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp).padding(top = 1.dp)
                            )
                            isReview -> Icon(
                                imageVector = Icons.Outlined.HourglassEmpty,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp).padding(top = 1.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp).padding(top = 1.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(text = stringResource(badgeLabelRes), tone = badgeTone)
                            }
                            Text(
                                text = "${stringResource(if (item.mandatory) R.string.elig_mandatory_tag else R.string.elig_optional_tag)} · ${stringResource(if (item.digilockerSupported) R.string.elig_source_dl_or_upload else R.string.elig_source_upload_only)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            when {
                                isMismatch && item.validationErrors.isNotEmpty() -> Text(
                                    text = item.validationErrors.joinToString(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                isMismatch -> Text(
                                    text = stringResource(R.string.elig_hint_mismatch),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                isUserVerified || isReview -> Text(
                                    text = stringResource(R.string.elig_hint_in_review),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                !isVerified -> Text(
                                    text = stringResource(
                                        if (item.digilockerSupported) R.string.elig_hint_connect_or_upload
                                        else R.string.elig_hint_upload_missing
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EligibilityReportCard(report: HybridEligibilityReportDto) {
    val (outcomeLabelRes, outcomeTone) = when (report.outcome) {
        "eligible" -> R.string.elig_outcome_eligible to BadgeTone.VERIFIED
        "ineligible" -> R.string.elig_outcome_ineligible to BadgeTone.DANGER
        "manual_review_required" -> R.string.elig_outcome_review to BadgeTone.SAFFRON
        else -> R.string.elig_outcome_insufficient to BadgeTone.PRIMARY
    }
    LokMitraCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.elig_report_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = report.schemeName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusBadge(text = stringResource(outcomeLabelRes), tone = outcomeTone)
        }
        if (report.contradictions.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = stringResource(R.string.elig_contradiction_label),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    report.contradictions.forEach { msg ->
                        Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            report.criteria.forEach { c ->
                val (resLabel, tone) = when (c.result) {
                    "satisfied" -> R.string.elig_result_satisfied to BadgeTone.VERIFIED
                    "not_satisfied" -> R.string.elig_result_not_satisfied to BadgeTone.DANGER
                    "verification_pending" -> R.string.elig_result_pending to BadgeTone.SAFFRON
                    else -> R.string.elig_result_missing to BadgeTone.PRIMARY
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = c.requirement,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusBadge(text = stringResource(resLabel), tone = tone)
                        }
                        if (c.explanation.isNotBlank()) {
                            Text(
                                text = c.explanation,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.elig_ocr_disclaimer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.elig_official_disclaimer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

internal fun documentStatusBadge(status: String, source: String? = null): Pair<Int, BadgeTone> = when (status.lowercase()) {
    "verified" -> {
        if (source.equals("digilocker", ignoreCase = true)) {
            R.string.digilocker_verified_badge to BadgeTone.VERIFIED
        } else {
            R.string.elig_status_verified to BadgeTone.VERIFIED
        }
    }
    "needs_correction" -> R.string.elig_status_needs_correction to BadgeTone.SAFFRON
    "rejected" -> R.string.elig_status_rejected to BadgeTone.DANGER
    "manual_review" -> {
        if (source.equals("manual_upload", ignoreCase = true)) {
            R.string.elig_status_verified_by_user to BadgeTone.PRIMARY
        } else {
            R.string.digilocker_status_in_review to BadgeTone.PRIMARY
        }
    }
    else -> R.string.elig_status_pending to BadgeTone.PRIMARY
}
