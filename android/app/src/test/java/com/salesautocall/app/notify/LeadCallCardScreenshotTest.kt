package com.salesautocall.app.notify

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * The lead card in its states, drawn on a stand-in for the phone's dark call
 * screen. Fictional fixtures only. Writes build/outputs/tour/21_lead_card*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class LeadCallCardScreenshotTest {

    private val now = Instant.now()
    private fun at(min: Long) = now.plus(min, ChronoUnit.MINUTES).toString()

    private val rohit = LeadRing.Hit(
        contactId = "c1", name = "Rohit Malhotra", temperature = "hot", status = "interested", hint = null,
        stage = "interested", budget = "45–60 L", project = "Green Valley Phase 2",
        lastCallAt = at(-26 * 60), summary = "Asked for the price list and loan details.",
        promise = "Send price list", nextAt = at(-90), visitAt = at(2 * 24 * 60 + 300),
    )
    private val dnc = LeadRing.Hit(
        contactId = "c2", name = "Sameer Khan", temperature = null, status = "dnc", hint = null,
        stage = "dnc", budget = "80 L – 1 Cr", lastCallAt = at(-3 * 24 * 60), dnc = true,
    )
    private val multi = LeadRing.Hit(contactId = "", name = "Multiple matching leads",
        temperature = null, status = null, hint = null, multi = true)

    private fun screen(build: (Activity) -> List<View>): Pair<Activity, View> {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(a).apply { setBackgroundColor(Color.parseColor("#121316")) }
        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (40 * resources.displayMetrics.density).toInt(), 0, 0)
        }
        val d = col.resources.displayMetrics.density
        build(a).forEach { v ->
            val wide = v !is TextView   // cards are layouts; chips are a single TextView
            col.addView(v, LinearLayout.LayoutParams(
                if (wide) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = (12 * d).toInt()
                if (wide) { leftMargin = (12 * d).toInt(); rightMargin = (12 * d).toInt() }
            })
        }
        root.addView(col)
        // Stand-in for the dialer's own controls at the bottom: the card must never reach them.
        root.addView(TextView(a).apply {
            text = "phone's own Answer / End buttons"
            setTextColor(Color.parseColor("#6B7280")); gravity = Gravity.CENTER
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 200, Gravity.BOTTOM).apply { bottomMargin = 120 })
        a.setContentView(root)
        return a to root
    }

    @Test
    fun leadCard() {
        val (_, a) = screen { listOf(LeadCallCard.preview(it, rohit, expanded = true)) }
        a.captureRoboImage("build/outputs/tour/21_lead_card.png")
        val (_, b) = screen {
            listOf(
                LeadCallCard.preview(it, dnc, expanded = true),
                LeadCallCard.preview(it, multi, expanded = true),
                LeadCallCard.preview(it, rohit, expanded = false),
                LeadCallCard.preview(it, dnc, expanded = false),
                LeadCallCard.preview(it, null, expanded = false),
            )
        }
        b.captureRoboImage("build/outputs/tour/22_lead_card_states.png")
        val (_, c) = screen {
            listOf(
                LeadCallCard.preview(it, rohit, expanded = true, missed = true, phone = "+91 98100 00000"),
                LeadCallCard.preview(it, null, expanded = true, phone = "+91 98765 00123"),
            )
        }
        c.captureRoboImage("build/outputs/tour/23_lead_card_missed_unknown.png")
    }
}
