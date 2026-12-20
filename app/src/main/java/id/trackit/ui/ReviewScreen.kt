package id.trackit.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.trackit.R
import id.trackit.core.Direction
import id.trackit.core.ReviewReason
import id.trackit.core.SourceApps
import id.trackit.domain.ReviewItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val noteWidth = 40.dp
private val noteGap = 14.dp

@Composable
internal fun ReviewScreen(
    load: Load<List<ReviewItem>>,
    zone: ZoneId,
    retry: () -> Unit,
    onReview: (ReviewItem) -> Unit,
) {
    val scrollError = if (load == Load.Error) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(Modifier.fillMaxSize().statusBarsPadding().then(scrollError)) {
        Text(
            stringResource(R.string.review),
            Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
        )
        LoadContent(load, retry) { pending ->
            if (pending.isEmpty()) {
                ReviewsDone()
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        Text(
                            stringResource(R.string.review_count, pending.size),
                            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    itemsIndexed(pending, key = { _, item -> item.id }) { index, item ->
                        if (index > 0) {
                            HorizontalDivider(Modifier.padding(start = 20.dp + noteWidth + noteGap, end = 20.dp))
                        }
                        ReviewRow(item, zone) { onReview(item) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewRow(item: ReviewItem, zone: ZoneId, onClick: () -> Unit) {
    val lineHeight = with(LocalDensity.current) {
        MaterialTheme.typography.titleMedium.lineHeight.toDp().coerceAtLeast(22.dp)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(onClickLabel = stringResource(R.string.review_transaction), onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
        NoteMark(
            item.suggestedAmountIdr,
            direction = null,
            modifier = Modifier.padding(top = (lineHeight - 22.dp) / 2, end = noteGap).size(noteWidth, 22.dp),
        )
        Column(Modifier.weight(1f)) {
            ReviewNotification(item, zone)
        }
        Icon(
            painterResource(R.drawable.ic_next),
            contentDescription = null,
            modifier = Modifier.padding(start = 8.dp, top = (lineHeight - 20.dp) / 2).size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ReviewNotification(item: ReviewItem, zone: ZoneId) {
    val reason = when (item.reason) {
        ReviewReason.NO_DIRECTION -> R.string.unclear_direction
        ReviewReason.AMBIGUOUS_AMOUNT -> R.string.unclear_amount
        ReviewReason.UNKNOWN_FORMAT -> R.string.unknown_format
        ReviewReason.HIDDEN_BY_ANDROID -> R.string.hidden_by_android
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(reason), style = MaterialTheme.typography.titleMedium)
        if (item.reason != ReviewReason.HIDDEN_BY_ANDROID) {
            val source = SourceApps.find(item.sourcePackage)?.displayName
            NotificationQuote(title = item.title.takeUnless { it.equals(source, ignoreCase = true) }.orEmpty(), text = item.text)
        }
        NotificationSource(item.sourcePackage, item.occurredAtMillis, zone)
    }
}

@Composable
internal fun NotificationQuote(text: String, title: String = "") {
    if (title.isBlank() && text.isBlank()) return
    val rule = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.drawBehind { drawRect(rule, size = Size(2.dp.toPx(), size.height)) }.padding(start = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.bodyMedium.tabular, color = ink)
        if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyMedium.tabular, color = ink)
    }
}

@Composable
internal fun NotificationSource(source: String, millis: Long, zone: ZoneId) {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)
    }
    val time = Instant.ofEpochMilli(millis).atZone(zone).format(formatter)
    Text(
        stringResource(R.string.source_time, SourceApps.find(source)?.displayName ?: source, time),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ReviewsDone() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).padding(top = 16.dp),
    ) {
        // Below the first denomination the outline uses neutral ink.
        NoteMark(0L, Direction.IN, Modifier.size(96.dp, 53.dp), corner = 6.dp)
        Text(
            stringResource(R.string.reviews_done),
            Modifier.padding(top = 20.dp, bottom = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            stringResource(R.string.no_reviews),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
