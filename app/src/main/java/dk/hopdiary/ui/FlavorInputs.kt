package dk.hopdiary.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dk.hopdiary.R
import dk.hopdiary.data.Beer
import dk.hopdiary.data.Occasion
import dk.hopdiary.data.Flavors

/** The word for a flavor key; null for a key this version does not know. */
@StringRes fun flavorLabel(key: String): Int? = when (key) {
    "citrus" -> R.string.flavor_citrus; "tropical" -> R.string.flavor_tropical; "pine" -> R.string.flavor_pine
    "bitter" -> R.string.flavor_bitter; "caramel" -> R.string.flavor_caramel; "roast" -> R.string.flavor_roast
    "chocolate" -> R.string.flavor_chocolate; "coffee" -> R.string.flavor_coffee; "vanilla" -> R.string.flavor_vanilla
    "sour" -> R.string.flavor_sour; "berry" -> R.string.flavor_berry; "spicy" -> R.string.flavor_spicy
    "floral" -> R.string.flavor_floral; "bready" -> R.string.flavor_bready; "dry" -> R.string.flavor_dry
    "creamy" -> R.string.flavor_creamy; else -> null
}

/** Toggle chips for the flavor words; keys this version does not know stay in [tags] untouched. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlavorChips(tags: String, onChange: (String) -> Unit) {
    Text(stringResource(R.string.flavors), style = MaterialTheme.typography.titleSmall)
    val on = Flavors.parse(tags)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Flavors.KEYS.forEach { k ->
            FilterChip(selected = k in on, onClick = { onChange(Flavors.toggle(tags, k)) }, label = { Text(stringResource(flavorLabel(k)!!)) })
        }
    }
}

/** Yes / No; tapping the chosen one again clears it (not answered). */
@Composable
fun BuyAgainChips(value: Boolean?, onChange: (Boolean?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.buy_again), style = MaterialTheme.typography.titleSmall)
        listOf(true to R.string.answer_yes, false to R.string.answer_no).forEach { (v, label) ->
            FilterChip(selected = value == v, onClick = { onChange(if (value == v) null else v) }, label = { Text(stringResource(label)) })
        }
    }
}

/** The word for "private" or "lodge"; null when not marked. */
@StringRes fun occasionLabel(key: String): Int? = when (key) {
    "private" -> R.string.occasion_private; "lodge" -> R.string.occasion_lodge; else -> null
}

/** Private / Lodge, each switched on and off by itself; none on: not marked. */
@Composable
fun OccasionChips(value: String, onChange: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.occasion), style = MaterialTheme.typography.titleSmall)
        Beer.OCCASIONS.forEach { v ->
            FilterChip(selected = Occasion.has(value, v), onClick = { onChange(Occasion.toggle(value, v)) }, label = { Text(stringResource(occasionLabel(v)!!)) })
        }
    }
}

/** "Lodge · Citrus, Coffee · Would buy again: Yes" for another member's tasting; "" when none is set. */
@Composable
fun flavorLine(tags: String, buyAgain: Boolean?, occasion: String): String {
    val words = Flavors.parse(tags).mapNotNull { flavorLabel(it) }.map { stringResource(it) }.joinToString(", ")
    val buy = buyAgain?.let { "${stringResource(R.string.buy_again)}: ${stringResource(if (it) R.string.answer_yes else R.string.answer_no)}" }.orEmpty()
    val where = Beer.OCCASIONS.filter { Occasion.has(occasion, it) }.map { stringResource(occasionLabel(it)!!) }.joinToString(" + ")
    return listOf(where, words, buy).filter { it.isNotEmpty() }.joinToString(" · ")
}
