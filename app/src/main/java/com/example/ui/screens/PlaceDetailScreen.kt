package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.LiveAppConfig
import com.example.data.model.Place
import com.example.data.model.Review
import com.example.ui.theme.VerifiedGreen
import com.example.ui.viewmodel.UiState
import kotlin.math.roundToInt

@Composable
fun PlaceDetailScreen(
    place: Place?,
    reviewsState: UiState<List<Review>>,
    config: LiveAppConfig,
    currentUserId: String,
    isSelectedForCompare: Boolean,
    tr: (String) -> String,
    onBack: () -> Unit,
    onToggleCompare: () -> Unit,
    onSubmitVerifiedReview: (rating: Int, recommends: Boolean, comment: String, invoiceRef: String, onDone: () -> Unit, onErr: (String) -> Unit) -> Unit,
    onSubmitPublicOpinion: (recommends: Boolean, comment: String, onDone: () -> Unit, onErr: (String) -> Unit) -> Unit,
    onPostOwnerReply: (reviewId: String, reply: String) -> Unit,
    onReportReview: (reviewId: String, reason: String) -> Unit
) {
    BackHandler { onBack() }

    if (place == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Place not found")
            TextButton(onClick = onBack) { Text("Back") }
        }
        return
    }

    val isOwner = place.ownerId == currentUserId
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Verified Reviews, 1 = Public Opinions

    // Verified Review form state
    var ratingSlider by remember { mutableFloatStateOf(9f) }
    var recommends by remember { mutableStateOf(true) }
    var invoiceInput by remember { mutableStateOf("") }
    var verifiedComment by remember { mutableStateOf("") }
    var opinionComment by remember { mutableStateOf("") }
    var opinionRecommends by remember { mutableStateOf(true) }
    var formError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    // Report dialog state
    var reportReviewId by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("") }

    if (reportReviewId != null) {
        AlertDialog(
            onDismissRequest = { reportReviewId = null },
            title = { Text(tr("report_abuse")) },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    label = { Text("سبب البلاغ / Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val rid = reportReviewId ?: return@Button
                    onReportReview(rid, reportReason)
                    reportReviewId = null
                    reportReason = ""
                }) { Text("إرسال / Send") }
            },
            dismissButton = {
                TextButton(onClick = { reportReviewId = null }) { Text("إلغاء") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("place_detail_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                FilterChip(
                    selected = isSelectedForCompare,
                    onClick = onToggleCompare,
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null) },
                    label = { Text(tr("nav_compare")) }
                )
            }

            // Place Header Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(place.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        if (place.verifiedBadge) {
                            Icon(Icons.Rounded.Verified, contentDescription = tr("verified_badge"), tint = VerifiedGreen)
                        }
                    }
                    Text(place.category, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    if (place.description.isNotBlank()) {
                        Text(place.description, style = MaterialTheme.typography.bodyLarge)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
                        Text(place.displayLocationLine(), style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("${place.phoneCode} ${place.businessPhone}", style = MaterialTheme.typography.bodyMedium)
                    }

                    // Official Rating Metrics
                    val avg = place.averageOutOf10
                    if (avg == null) {
                        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(14.dp)) {
                            Text(
                                text = tr("no_reviews_yet"),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("${"%.1f".format(avg)} / 10", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                    Text("${place.verifiedCount} ${tr("reviews_count_label")}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("${place.satisfactionPercent ?: 0}%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                    Text(tr("satisfaction_label"), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Tab switcher: Verified Reviews vs Public Opinions (separate!)
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(tr("verified_review_tab")) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(tr("public_opinion_tab")) }
                )
            }

            if (selectedTab == 0) {
                // Verified Buyer Review Form
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(tr("verified_review_tab"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = invoiceInput,
                            onValueChange = { invoiceInput = it },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null) },
                            label = { Text(tr("invoice_number_hint")) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("review_invoice_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${ratingSlider.roundToInt()} / 10", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("أوصي به / Recommend")
                                Switch(checked = recommends, onCheckedChange = { recommends = it })
                            }
                        }
                        Slider(
                            value = ratingSlider,
                            onValueChange = { ratingSlider = it },
                            valueRange = 1f..10f,
                            steps = 8
                        )
                        OutlinedTextField(
                            value = verifiedComment,
                            onValueChange = { verifiedComment = it },
                            label = { Text("تجربتك الحقيقية / Your review") },
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("review_comment_input")
                        )
                        if (formError != null) {
                            Text(formError!!, color = MaterialTheme.colorScheme.error)
                        }
                        Button(
                            onClick = {
                                isSubmitting = true
                                formError = null
                                onSubmitVerifiedReview(
                                    ratingSlider.roundToInt(),
                                    recommends,
                                    verifiedComment,
                                    invoiceInput,
                                    {
                                        isSubmitting = false
                                        verifiedComment = ""
                                        invoiceInput = ""
                                    },
                                    { err ->
                                        isSubmitting = false
                                        formError = err
                                    }
                                )
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("submit_verified_review_button")
                        ) {
                            if (isSubmitting) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            else Text(tr("submit_verified_review"))
                        }
                    }
                }
            } else {
                // Separate Unverified Public Opinion Form (does NOT affect official score)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "الآراء العامة تظهر منفصلة ولا تدخل في الدرجة الرسمية.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("انطباع إيجابي / Positive")
                            Switch(checked = opinionRecommends, onCheckedChange = { opinionRecommends = it })
                        }
                        OutlinedTextField(
                            value = opinionComment,
                            onValueChange = { opinionComment = it },
                            label = { Text("رأيك العام / Public opinion") },
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (formError != null) {
                            Text(formError!!, color = MaterialTheme.colorScheme.error)
                        }
                        OutlinedButton(
                            onClick = {
                                isSubmitting = true
                                formError = null
                                onSubmitPublicOpinion(
                                    opinionRecommends,
                                    opinionComment,
                                    {
                                        isSubmitting = false
                                        opinionComment = ""
                                    },
                                    { err ->
                                        isSubmitting = false
                                        formError = err
                                    }
                                )
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(tr("submit_opinion"))
                        }
                    }
                }
            }

            // Reviews List
            when (reviewsState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> Text(reviewsState.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    val targetKind = if (selectedTab == 0) "verified" else "opinion"
                    val list = reviewsState.data.filter { it.kind == targetKind }
                    if (list.isEmpty()) {
                        Text(tr("no_reviews_yet"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        list.forEach { review ->
                            ReviewItemCard(
                                review = review,
                                isOwner = isOwner,
                                tr = tr,
                                onPostReply = { reply -> onPostOwnerReply(review.id, reply) },
                                onReport = { reportReviewId = review.id }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ReviewItemCard(
    review: Review,
    isOwner: Boolean,
    tr: (String) -> String,
    onPostReply: (String) -> Unit,
    onReport: () -> Unit
) {
    var replyDraft by remember { mutableStateOf("") }
    var showReplyInput by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(review.authorName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (review.kind == "verified") {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                            Text(
                                text = "✓ ${tr("verified_badge")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (review.kind == "verified") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Text("${review.rating}/10", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (review.suspiciousFlag) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                    Text(tr("suspicious_warning"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }

            Text(review.comment, style = MaterialTheme.typography.bodyLarge)

            if (!review.ownerReply.isNullOrBlank()) {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("رد المالك / Owner Reply", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(review.ownerReply, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isOwner && review.ownerReply.isNullOrBlank()) {
                    TextButton(onClick = { showReplyInput = !showReplyInput }) {
                        Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("رد علني / Reply")
                    }
                }
                TextButton(onClick = onReport) {
                    Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(tr("report_abuse"))
                }
            }

            if (showReplyInput) {
                OutlinedTextField(
                    value = replyDraft,
                    onValueChange = { replyDraft = it },
                    label = { Text(tr("owner_reply_hint")) },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onPostReply(replyDraft)
                        showReplyInput = false
                        replyDraft = ""
                    }
                ) { Text("نشر الرد / Publish Reply") }
            }
        }
    }
}
