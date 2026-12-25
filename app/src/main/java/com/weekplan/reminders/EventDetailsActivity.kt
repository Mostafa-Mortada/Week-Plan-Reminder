package com.weekplan.reminders

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commit
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Hosts [EventDetailsFragment] outside [MainActivity] so Back returns straight to Week Overview. */
class EventDetailsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = FragmentContainerView(this).apply {
            id = R.id.planner_container
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        setContentView(container)

        ViewCompat.setOnApplyWindowInsetsListener(container) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, maxOf(systemBars.bottom, ime.bottom))
            insets
        }

        if (savedInstanceState == null) {
            val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
            val occurrenceDate = intent.getStringExtra(EXTRA_OCCURRENCE_DATE)?.let { raw ->
                try {
                    LocalDate.parse(raw)
                } catch (_: DateTimeParseException) {
                    null
                }
            }
            if (eventId <= 0L || occurrenceDate == null) {
                finish()
                return
            }

            supportFragmentManager.commit {
                replace(R.id.planner_container, EventDetailsFragment.newInstance(eventId, occurrenceDate))
            }
        }
    }

    companion object {
        private const val EXTRA_EVENT_ID = "com.weekplan.reminders.extra.EVENT_ID"
        private const val EXTRA_OCCURRENCE_DATE = "com.weekplan.reminders.extra.OCCURRENCE_DATE"

        fun intent(context: Context, eventId: Long, occurrenceDate: LocalDate): Intent =
            Intent(context, EventDetailsActivity::class.java)
                .putExtra(EXTRA_EVENT_ID, eventId)
                .putExtra(EXTRA_OCCURRENCE_DATE, occurrenceDate.toString())
    }
}
