package com.repmacro.app

import android.animation.ValueAnimator
import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.test.core.app.ActivityScenario
import com.repmacro.app.data.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

@OptIn(ExperimentalTestApi::class)
class IntroTest : Driver() {
    private fun playing() = rule.onAllNodesWithTag("intro").fetchSemanticsNodes().isNotEmpty()
    private fun play(name: String) {
        rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(48); var at = 48L
        for (t in listOf(250L, 450L, 700L, 780L, 950L, 1300L, 1450L)) { rule.mainClock.advanceTimeBy(t - at); at = t; assertTrue("$t", playing()); shot("intro-$name-$t") }
        rule.mainClock.advanceTimeBy(400); assertFalse("over in less than two seconds", playing())
    }
    private fun speed(f: Float) = ReflectionHelpers.callStaticMethod<Any?>(ValueAnimator::class.java, "setDurationScale", ReflectionHelpers.ClassParameter.from(Float::class.javaPrimitiveType, f))
    @After fun normal() { speed(1f) }

    @Test fun plays() { play("dark"); rule.mainClock.autoAdvance = true; see("Weekly nutrition") }
    @Test fun playsInTheChosenLook() { app.repo.settings.update { it.copy(look = Look(Background.LIGHT, colors = Look.CLEAR, wall = Wall.FOREST)) }; play("light") }

    @Test fun aTouchSkipsIt() {
        rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(300); assertTrue(playing())
        val food = rule.onNode(hasText("Food") and isSelectable()).fetchSemanticsNode().boundsInRoot.center
        rule.onNodeWithTag("intro").performTouchInput { down(Offset(food.x, food.y)); up() }
        rule.mainClock.advanceTimeBy(250); assertFalse(playing())
        rule.mainClock.autoAdvance = true; rule.waitForIdle(); rule.onNode(hasText("Dashboard") and isSelectable()).assertIsSelected()
        tab("Food"); see("kcal left")
    }

    @Test fun onlyWhenOpenedFresh() {
        see("Weekly nutrition"); assertFalse(playing()); rule.mainClock.autoAdvance = false
        rule.activityRule.scenario.recreate(); rule.mainClock.advanceTimeBy(100); assertFalse("after turning the phone", playing())
        fun starts(open: String?): Boolean {
            val i = Intent(app, MainActivity::class.java).apply { open?.let { putExtra(MainActivity.OPEN, it) } }
            return ActivityScenario.launch<MainActivity>(i).use { s -> var on = false; s.onActivity { on = ReflectionHelpers.callInstanceMethod(it, "getIntro") }; on }
        }
        assertTrue(starts(null)); assertFalse("from a notification", starts("diary"))
        speed(0f); assertFalse("without animations", starts(null))
    }
}
