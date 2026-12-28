// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.util.Log

/** Made-up notifications for the test phone. This file is not in a release. */
class Samples : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val m = context.getSystemService(NotificationManager::class.java)
        if (intent.getBooleanExtra("clear", false)) { m.cancelAll(); session?.release(); session = null; return }
        m.createNotificationChannel(NotificationChannel("loud", "Loud", NotificationManager.IMPORTANCE_DEFAULT))
        m.createNotificationChannel(NotificationChannel("silent", "Silent", NotificationManager.IMPORTANCE_LOW))
        fun base(channel: String, title: String, text: String) = Notification.Builder(context, channel).setSmallIcon(R.drawable.ic_shade).setContentTitle(title).setContentText(text)
        // One thing that is going on, for the status bar
        when (intent.getStringExtra("live")) {
            "call" -> { m.notify(9, base("loud", "Robin", "Call").setCategory(Notification.CATEGORY_CALL).setOngoing(true).setUsesChronometer(true).setShowWhen(true).setWhen(System.currentTimeMillis() - 161_000).build()); return }
            "trouble" -> { m.notify(9, base("loud", "Home Server", "Does not answer").setCategory(Notification.CATEGORY_ERROR).build()); return }
            "timer" -> { m.notify(9, base("loud", "Tea", "Timer").setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true).setWhen(System.currentTimeMillis() + 252_000).build()); return }
            "music" -> { session?.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).setActions(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY).build()); return }
            "none" -> { m.cancel(9); return }
        }
        val me = Person.Builder().setName("Me").build(); val robin = Person.Builder().setName("Robin").build()
        val now = System.currentTimeMillis()
        val reply = PendingIntent.getBroadcast(context, 1, Intent(context, SampleAnswer::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val box = RemoteInput.Builder("words").setLabel("Reply").setChoices(arrayOf("Yes", "On my way", "Call me")).build()
        m.notify(1, base("loud", "Robin", "").setCategory(Notification.CATEGORY_MESSAGE).setStyle(
            Notification.MessagingStyle(me).addMessage("We start at 7:30.", now - 600_000, robin).addMessage("I will be there!", now - 500_000, null as Person?).addMessage("Are you bringing the dessert?", now - 240_000, robin),
        ).addAction(Notification.Action.Builder(null, "Reply", reply).addRemoteInput(box).build()).build())
        m.notify(2, base("loud", "Missed call from Sam", "Two times").setCategory(Notification.CATEGORY_MISSED_CALL).build())
        m.notify(3, base("loud", "Update ready", "Contacts is being saved").setProgress(100, 62, false).build())
        m.notify(4, base("silent", "All folders are the same", "A quiet one").build())
        m.notify(5, base("silent", "Twelve photos saved", "Another quiet one").build())
        m.notify(6, base("loud", "", "").build())
        if (session == null) session = MediaSession(context.applicationContext, "sample").apply {
            setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Evening walk").putString(MediaMetadata.METADATA_KEY_ARTIST, "Made-up band").build())
            setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).setActions(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY).build())
            setCallback(object : MediaSession.Callback() { override fun onPause() { Log.i("ShadeTest", "music paused"); setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PAUSED, 0, 1f).build()) } })
            isActive = true
        }
    }
    private companion object { var session: MediaSession? = null }
}

class SampleAnswer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i("ShadeTest", "answer received: ${RemoteInput.getResultsFromIntent(intent)?.getCharSequence("words")}")
        context.getSystemService(NotificationManager::class.java).cancel(1)
    }
}
