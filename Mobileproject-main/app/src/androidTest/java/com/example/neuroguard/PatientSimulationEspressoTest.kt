package com.example.neuroguard

import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.hamcrest.Description
import org.hamcrest.Matcher
import org.hamcrest.TypeSafeMatcher
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PatientSimulationEspressoTest {

    @Test
    fun simulationEventuallyShowsRedStressCardAndBreathingButton() {
        ActivityScenario.launch(PatientActivity::class.java).use {
            var stressDetected = false
            for (attempt in 1..40) {
                onView(withId(R.id.btnSimulateReading)).perform(click())
                try {
                    onView(withId(R.id.btnStartBreathing))
                        .check(matches(withEffectiveVisibility(Visibility.VISIBLE)))
                    stressDetected = true
                    break
                } catch (_: AssertionError) {
                    // A normal random sample is valid; continue until a stress sample is generated.
                }
            }

            check(stressDetected) { "No high-stress sample was generated in 40 attempts" }
            onView(withId(R.id.tvStressState))
                .check(matches(withText(MockSensorEngine.HIGH_STRESS_STATUS)))
            onView(withId(R.id.btnStartBreathing))
                .check(matches(withEffectiveVisibility(Visibility.VISIBLE)))
            onView(withId(R.id.layoutStressStatus))
                .check(matches(backgroundColorIs(android.graphics.Color.rgb(229, 57, 53))))
        }
    }

    private fun backgroundColorIs(expectedColor: Int): Matcher<View> = object : TypeSafeMatcher<View>() {
        override fun describeTo(description: Description) {
            description.appendText("has background color $expectedColor")
        }

        override fun matchesSafely(view: View): Boolean {
            val drawable = view.background?.mutate() as? GradientDrawable ?: return false
            return drawable.color?.defaultColor == expectedColor
        }
    }
}
