package com.ms.jhaanko.peek

data class BatteryState(val percent: Int, val charging: Boolean)

const val LOW_BATTERY_PERCENT = 20

/** The character asks for a charger when the battery drops to one of these. */
private val CHARGE_REMINDERS = listOf(15, 10, 5)

val BatteryState.needsCharge: Boolean get() = !charging && percent <= CHARGE_REMINDERS.first()

/** Once per step, also when the level jumps over it. [before] is null when the app has just started. */
fun chargeReminderDue(before: BatteryState?, now: BatteryState): Boolean =
    now.needsCharge && (before == null || CHARGE_REMINDERS.any { before.percent > it && now.percent <= it })

enum class Mood {
    HAPPY, NORMAL, SLEEPY, FAINTED, CHARGING;

    companion object {
        fun of(battery: BatteryState): Mood = when {
            battery.charging -> CHARGING
            battery.percent <= 5 -> FAINTED
            battery.percent <= LOW_BATTERY_PERCENT -> SLEEPY
            battery.percent >= 90 -> HAPPY
            else -> NORMAL
        }
    }
}
