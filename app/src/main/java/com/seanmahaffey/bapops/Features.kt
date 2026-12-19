package com.seanmahaffey.bapops

/**
 * Temporary scope switch. The app is being cut back to driving (mileage)
 * only while that part is cleaned up. Expenses, Donations and Vase Activity
 * are hidden from the home screen and skipped by Sync Now - their code,
 * screens and any locally saved rows are untouched. Flip to true to bring
 * them all back.
 */
object Features {
    const val NON_DRIVING_ENABLED = false
}
