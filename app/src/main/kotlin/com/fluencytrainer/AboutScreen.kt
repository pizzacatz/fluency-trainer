package com.fluencytrainer

import android.view.View
import android.widget.ScrollView

/** In-app primer on Precision Teaching and how this app applies it. */
class AboutScreen(act: MainActivity) : Screen(act) {
    override val title = "About Precision Teaching"

    override fun createView(): View = ScrollView(act).apply {
        addView(act.vertical(20) {
            fun h(s: String) = add(act.text(s, 19f, bold = true), top = 20, bottom = 6)
            fun p(s: String) = add(act.text(s, 15f), bottom = 4)

            p("Precision Teaching (PT) was developed by Ogden Lindsley in the 1960s. It is not a " +
                "curriculum. It is a way of measuring learning so that learner and teacher can see, " +
                "day by day, whether what they are doing is working. Four guiding principles:")

            h("1. Focus on observable behavior")
            p("Count things a person actually does: says an answer, writes a digit, names a note. " +
                "“Understands fractions” can’t be counted. “Says the answer to a fraction card” can. " +
                "Each card in your deck is one countable response.")

            h("2. Frequency is the measure")
            p("PT measures count per unit of time (here, per minute), not percent correct. Two " +
                "learners can both score 100% while one answers 10 cards a minute and the other 60, " +
                "and only the second is fluent. Frequency shows that difference. Accurate, fast " +
                "responding lasts longer, holds up under distraction and is easier to build on. That " +
                "is why this app shows counts per minute and never percentages.")

            h("3. The Standard Celeration Chart")
            p("Results go on a standard chart with a multiply (logarithmic) vertical scale and " +
                "calendar days across. On that scale equal ratios look equal: going from 5 to 10 a " +
                "minute is the same climb as going from 50 to 100. Learning then shows up as a " +
                "straight line. Its slope is the celeration, a weekly multiplier such as ×1.5 (up " +
                "50% a week) or ÷1.2. Because every chart uses the same scale, any two charts can " +
                "be compared at a glance.")

            h("4. The learner knows best")
            p("If the learner isn’t progressing, the program is what needs to change, not the " +
                "learner. The chart is the learner’s way of “telling” us. A flat or falling " +
                "Corrects line, or Not Yets that don’t drop, is a signal to change something: " +
                "smaller decks, a different card set, more practice or a new strategy. Then watch " +
                "what the next week of data says.")

            h("SAFMEDS")
            p("Say All Fast, Minute Every Day, Shuffled. Shuffle the deck, then for one minute " +
                "look at each card, say the answer, and sort it into Correct or Not Yet. The clock " +
                "never stops for an error. “Not Yet” is used instead of “wrong” because those are " +
                "cards still on their way to fluency. Do one timing a day and chart it. Typical " +
                "goals for simple see/say facts are 40–60+ correct per minute with few Not Yets, but " +
                "set aims that suit the skill and the learner.")

            h("Reading your chart")
            p("● dots are Corrects per minute. × marks are Not Yets per minute.\n" +
                "The short dash under each day is the record floor (1 ÷ minutes timed). A zero is " +
                "plotted just below it.\n" +
                "Dashed lines are celeration lines, drawn once there are 3 or more days of data. On " +
                "this chart a ×2-per-week line rises at about 34°, as on the printed SCC.\n" +
                "Best picture: Corrects going up and Not Yets going down, a “learning picture” " +
                "shaped like an opening jaw.")

            h("Privacy")
            p("Your decks and timings stay on this device unless you export them yourself. The " +
                "only network use is the update check: the app asks GitHub for the latest release " +
                "of Fluency Trainer (no account, no analytics, nothing about you or your data is " +
                "sent) and, if you choose, downloads the new version.")

            h("Updates")
            p("You have version ${act.updates.currentVersion()}. The app checks for a new version " +
                "at most once a day. Updates download inside the app and Android asks you to " +
                "confirm the install. Your decks and timings are kept.")
            add(act.button("Check for updates now") { act.updates.check(manual = true) }, top = 8)
            add(android.widget.Switch(act).apply {
                text = "Check automatically (daily)"
                setTextColor(act.color(R.color.text))
                isChecked = act.updates.autoCheck
                setOnCheckedChangeListener { _, on -> act.updates.autoCheck = on }
                setPadding(0, act.dp(12), 0, act.dp(12))
            }, top = 8)
        })
    }
}
