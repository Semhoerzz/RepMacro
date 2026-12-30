package com.repmacro.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repmacro.app.Online
import com.repmacro.app.R
import com.repmacro.app.data.Food
import com.repmacro.app.data.FoodInfo
import com.repmacro.app.data.Meal
import com.repmacro.app.data.MyMeal
import com.repmacro.app.data.Source

@Composable
fun SearchScreen(
    meal: Meal, intoMeal: Boolean, query: String, recent: List<Food>, mine: List<Food>, generic: List<FoodInfo>, online: Online, lookingUp: Boolean,
    onQuery: (String) -> Unit, onSearchOnline: () -> Unit, onScan: () -> Unit,
    onFood: (Food) -> Unit, onInfo: (FoodInfo) -> Unit, onCreate: () -> Unit, onQuickAdd: () -> Unit,
    meals: List<MyMeal>, onMeal: (MyMeal) -> Unit, onLogMeal: (MyMeal) -> Unit, onNewMeal: () -> Unit, onBack: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var allMeals by rememberSaveable { mutableStateOf(false) }
    fun submit() { keyboard?.hide(); onSearchOnline() }
    Column(Modifier.fillMaxSize()) {
        BackBar(if (intoMeal) "Add to your meal" else "Add to ${meal.label.lowercase()}", onBack)
        TextField(
            value = query, onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Food, brand or barcode") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isEmpty()) IconButton(onClick = onScan) { Icon(painterResource(R.drawable.ic_barcode), "Scan barcode") }
                else IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Clear, "Clear") }
            },
            singleLine = true, shape = FieldShape, colors = fieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
        )
        if (lookingUp) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            if (query.isBlank()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val pad = PaddingValues(horizontal = 8.dp)
                        OutlinedButton(onScan, Modifier.weight(1f), contentPadding = pad) { FitText("Scan") }
                        OutlinedButton(onQuickAdd, Modifier.weight(1f), contentPadding = pad) { FitText("Quick add") }
                        OutlinedButton(onCreate, Modifier.weight(1f), contentPadding = pad) { FitText("New food") }
                    }
                }
                if (!intoMeal) {
                    item { SectionTitle("My meals", action = if (meals.isEmpty()) null else "New meal", onAction = onNewMeal) }
                    if (meals.isEmpty()) item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Put together a meal once, then log all of it in one tap.", Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onNewMeal, Modifier.fillMaxWidth()) { Text("Make your own meal") }
                        }
                    }
                    val few = if (allMeals || meals.size <= FEW_MEALS + 1) meals else meals.take(FEW_MEALS)
                    items(few, key = { "meal ${it.meal.id}" }) { m -> MealRow(m, meal, { onMeal(m) }, { onLogMeal(m) }) }
                    if (few.size < meals.size) item { OutlinedButton({ allMeals = true }, Modifier.fillMaxWidth()) { Text("Show all ${meals.size} meals") } }
                }
                if (recent.isEmpty()) item {
                    Text(
                        "Foods you log will show up here so you can add them again in one tap.",
                        Modifier.padding(top = 24.dp, start = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else foods("Starred and recent", recent, onFood)
            } else {
                val found = if (intoMeal) emptyList() else meals.filter { it.matches(query) }
                if (found.isNotEmpty()) {
                    item { SectionTitle("My meals") }
                    items(found, key = { "meal ${it.meal.id}" }) { m -> MealRow(m, meal, { onMeal(m) }, { onLogMeal(m) }) }
                }
                if (mine.isNotEmpty()) foods("Your foods", mine, onFood)
                item { SectionTitle("Packaged products") }
                when (online) {
                    Online.Idle -> item {
                        OutlinedButton({ submit() }, Modifier.fillMaxWidth()) {
                            Text("Search Open Food Facts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Online.Loading -> item {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Searching Open Food Facts")
                        }
                    }
                    is Online.Failed -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(online.message)
                            OutlinedButton({ submit() }) { Text("Try again") }
                        }
                    }
                    is Online.Done ->
                        if (online.foods.isEmpty()) item { Text("No products found. Try fewer words, or scan the barcode.") }
                        else items(online.foods) { FoodRow(it, null, false) { onInfo(it) } }
                }
                if (generic.isNotEmpty()) {
                    item { SectionTitle("Everyday foods (USDA)") }
                    items(generic, key = { it.code }) { FoodRow(it, null, false) { onInfo(it) } }
                }
                item {
                    OutlinedButton(onCreate, Modifier.fillMaxWidth().padding(top = 20.dp)) { Text("Can't find it? Add your own food") }
                }
            }
        }
    }
}

private const val FEW_MEALS = 4

private fun LazyListScope.foods(title: String, foods: List<Food>, onFood: (Food) -> Unit) {
    item { SectionTitle(title) }
    items(foods, key = { it.id }) { f -> FoodRow(f.info, f, f.favorite) { onFood(f) } }
}

@Composable
private fun FoodRow(info: FoodInfo, food: Food?, starred: Boolean, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Show the numbers for the amount used last time, or per 100 g/ml for something new.
    val unit = food?.lastUnit?.let { u -> info.units.find { it.label == u } }
    val amount = food?.lastAmount
    val measures = LocalMeasures.current
    val (qty, label) = if (unit != null && amount != null) amount * unit.size to amountText(amount, unit.label)
    else measures.reference(info.base)
    val n = info.per100 * (qty / 100)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FoodPicture(info.image, 48.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (starred) Icon(Icons.Filled.Star, "Starred", Modifier.size(16.dp))
                Text(info.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val sub = listOf(info.brand, label, if (food != null && info.source == Source.CUSTOM) "my food" else "")
                .filter { it.isNotBlank() }.joinToString(", ")
            Text(sub, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(measures.energyText(n.kcal), style = MaterialTheme.typography.bodyLarge)
            Text(macroLine(n), style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}
