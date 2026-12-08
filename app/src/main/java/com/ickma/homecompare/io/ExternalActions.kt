package com.ickma.homecompare.io

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.widget.Toast
import com.ickma.homecompare.data.Home

/** Opens other apps: phone, email, browser, calendar, share sheet. Shows a message if no app can do it. */
object ExternalActions {
    fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    private fun start(context: Context, intent: Intent, missing: String) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            toast(context, missing)
        } catch (e: SecurityException) {
            toast(context, missing)
        }
    }

    fun dial(context: Context, phone: String) =
        start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone.trim()))), "No phone app on this device.")

    fun email(context: Context, to: String, subject: String) =
        start(
            context,
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(to.trim())))
                .putExtra(Intent.EXTRA_SUBJECT, subject),
            "No email app on this device.",
        )

    fun openUrl(context: Context, url: String) {
        val u = url.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
        start(context, Intent(Intent.ACTION_VIEW, Uri.parse(u)), "No browser on this device.")
    }

    fun share(context: Context, title: String, text: String) =
        start(
            context,
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text),
                title,
            ),
            "No app on this device can share text.",
        )

    fun addToCalendar(context: Context, home: Home) {
        val v = home.visit ?: return
        val intent =
            Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, "Visit: ${home.title}")
                .putExtra(CalendarContract.Events.EVENT_LOCATION, home.address)
                .putExtra(
                    CalendarContract.Events.DESCRIPTION,
                    listOf(v.contactName, v.phone, v.email, v.note, home.listingUrl).filter { it.isNotBlank() }.joinToString("\n"),
                )
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, v.atMillis)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, v.atMillis + 60 * 60_000L)
        start(context, intent, "No calendar app on this device. The visit is saved in Home Compare.")
    }
}
