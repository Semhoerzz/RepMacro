package com.repmacro.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

const val MAX_SERVINGS = 50

/** A meal the user put together, ready to log. Not to be confused with [Meal], the time of day. */
@Entity(tableName = "saved_meals")
data class SavedMeal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    /** How many servings all ingredients make together. */
    val servings: Int = 1,
    val lastUsed: Long = 0,
) {
    val title: String get() = name.ifBlank { "My meal" }
}

/** Keeps its own copy of the food, like a diary line. */
@Entity(
    tableName = "ingredients", indices = [Index("mealId")],
    foreignKeys = [ForeignKey(SavedMeal::class, ["id"], ["mealId"], onDelete = ForeignKey.CASCADE)],
)
data class Ingredient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealId: Long, val position: Int,
    @Embedded val info: FoodInfo,
    val amount: Double,
    val unit: String,
    /** amount x unit, in base units. */
    val quantity: Double,
) {
    val nutrients: Nutrients get() = info.per100 * (quantity / 100.0)
    fun of(newAmount: Double) = copy(amount = newAmount, quantity = quantity / amount * newAmount)
}

data class MyMeal(
    @Embedded val meal: SavedMeal,
    @Relation(parentColumn = "id", entityColumn = "mealId") val rawItems: List<Ingredient>,
) {
    val items: List<Ingredient> get() = rawItems.sortedBy { it.position }
    val total: Nutrients get() = rawItems.map { it.nutrients }.total()
    val perServing: Nutrients get() = total * (1.0 / meal.servings)
    /** What it's mostly made of comes first. */
    val images: List<String> get() = rawItems.sortedByDescending { it.nutrients.kcal }.mapNotNull { it.info.image?.ifEmpty { null } }.distinct()

    /** As one line in the diary. One serving counts as 100 units, see [Base.SERVING]. */
    fun toFood() = FoodInfo(meal.title, source = Source.MEAL, base = Base.SERVING, per100 = perServing, image = images.firstOrNull().orEmpty())

    fun matches(query: String): Boolean {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return words.isNotEmpty() && words.all { it in meal.title.lowercase() }
    }
}
