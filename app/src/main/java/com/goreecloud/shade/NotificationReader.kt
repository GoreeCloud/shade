// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow

/** What a row shows. The original stays here so that its buttons can be used. */
internal class Entry(val note: Note, val source: StatusBarNotification, context: Context) {
    private val extras: Bundle = source.notification.extras
    val title = text(Notification.EXTRA_CONVERSATION_TITLE).ifEmpty { text(Notification.EXTRA_TITLE) }
    val text = text(Notification.EXTRA_BIG_TEXT).ifEmpty { text(Notification.EXTRA_TEXT) }
    val picture: Icon? = source.notification.getLargeIcon()
    val clearable = source.isClearable
    val time = source.notification.`when`.takeIf { it > 0 } ?: source.postTime
    val progress: Float? = extras.getInt(Notification.EXTRA_PROGRESS_MAX).takeIf { it > 0 && !extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE) }
        ?.let { (extras.getInt(Notification.EXTRA_PROGRESS).toFloat() / it).coerceIn(0f, 1f) }
    val appName: String
    val answer: Notification.Action? = source.notification.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
    val buttons: List<Notification.Action> = source.notification.actions.orEmpty().filter { it !== answer && it.actionIntent != null && !it.title.isNullOrBlank() }.take(2)
    val lines: List<Pair<String, Boolean>>
    val suggestions: List<String> = answer?.remoteInputs?.firstOrNull { it.allowFreeFormInput }?.choices.orEmpty().map { it.toString() }.filter { it.isNotBlank() }.take(3)

    init {
        val packages = context.packageManager
        appName = runCatching { packages.getApplicationLabel(packages.getApplicationInfo(source.packageName, 0)).toString() }.getOrDefault(source.packageName)
        @Suppress("DEPRECATION")
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.let { Notification.MessagingStyle.Message.getMessagesFromBundleArray(it) }.orEmpty()
        lines = messages.takeLast(4).map { it.text?.toString().orEmpty().take(LONGEST) to (it.senderPerson == null) }
    }

    /** Texts come from other apps. A very long one must not make the shade slow. */
    private fun text(name: String) = extras.getCharSequence(name)?.toString().orEmpty().trim().take(LONGEST)

    private companion object { const val LONGEST = 1200 }
}

/** Reads the notifications of this phone. They stay in memory: nothing is saved, logged or sent. */
class NotificationReader : NotificationListenerService() {
    override fun onListenerConnected() { reader = this; connected.value = true; quietNow.value = isQuiet(); refresh() }
    override fun onListenerDisconnected() { reader = null; connected.value = false; entries.value = emptyList() }
    override fun onDestroy() { onListenerDisconnected(); super.onDestroy() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()
    override fun onInterruptionFilterChanged(interruptionFilter: Int) { quietNow.value = isQuiet() }
    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = refresh()

    private fun refresh() {
        val ranks = runCatching { currentRanking }.getOrNull() ?: return
        val all = runCatching { activeNotifications }.getOrNull() ?: return
        entries.value = all.mapNotNull { sbn ->
            val rank = Ranking()
            if (!ranks.getRanking(sbn.key, rank) || rank.isSuspended) return@mapNotNull null
            val n = sbn.notification
            val messages = n.extras.containsKey(Notification.EXTRA_MESSAGES)
            val own = sbn.packageName == "com.goreecloud" || sbn.packageName.startsWith("com.goreecloud.")
            val clock = n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
            val down = clock && n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
            val kind = when {
                n.category == Notification.CATEGORY_CALL && sbn.isOngoing -> Kind.Call
                n.category == Notification.CATEGORY_MISSED_CALL -> Kind.Missed
                own && n.category == Notification.CATEGORY_ERROR -> Kind.Trouble
                down -> Kind.Timer
                else -> Kind.Plain
            }
            val note = Note(
                key = sbn.key, app = sbn.packageName, group = sbn.groupKey.takeIf { sbn.isGroup }, summary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                conversation = messages || rank.isConversation || n.category in PEOPLE,
                silent = rank.importance <= NotificationManager.IMPORTANCE_LOW, media = n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION),
                time = sbn.postTime, rank = rank.rank, kind = kind, moment = n.`when`.takeIf { clock && it > 0 },
                // Minus 1000 means that the person chose nothing special for this app.
                hidden = (rank.lockscreenVisibilityOverride.takeIf { it != -1000 } ?: n.visibility) == Notification.VISIBILITY_SECRET,
            )
            // An app may draw its notification itself and leave out the words. It is shown with the app's name. Only an empty cover of a group stays away.
            Entry(note, sbn, this).takeIf { !note.summary || note.media || it.title.isNotEmpty() || it.text.isNotEmpty() }
        }
    }

    internal companion object {
        val entries = MutableStateFlow<List<Entry>>(emptyList())
        val connected = MutableStateFlow(false)
        val quietNow = MutableStateFlow(false)
        private var reader: NotificationReader? = null
        private val PEOPLE = setOf(Notification.CATEGORY_MESSAGE, Notification.CATEGORY_CALL, Notification.CATEGORY_MISSED_CALL)

        fun name(context: Context) = ComponentName(context, NotificationReader::class.java)
        fun remove(entry: Entry) { runCatching { reader?.cancelNotification(entry.source.key) } }
        fun later(entry: Entry, minutes: Int) { runCatching { reader?.snoozeNotification(entry.source.key, minutes * 60_000L) } }
        fun quiet(on: Boolean) { runCatching { reader?.requestInterruptionFilter(if (on) INTERRUPTION_FILTER_PRIORITY else INTERRUPTION_FILTER_ALL) } }
        fun isQuiet() = runCatching { reader?.currentInterruptionFilter }.getOrNull().let { it != null && it > INTERRUPTION_FILTER_ALL }

        /** Opens what the app prepared. The person tapped it, so a new page may come to the front. */
        fun send(intent: PendingIntent?, context: Context, fill: Intent? = null): Boolean = runCatching {
            val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
            intent?.send(context, 0, fill, null, null, null, options.toBundle())
            intent != null
        }.getOrDefault(false)

        fun answer(entry: Entry, words: String, context: Context): Boolean {
            val action = entry.answer ?: return false
            val inputs = action.remoteInputs ?: return false
            val fill = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            val results = Bundle().apply { inputs.filter { it.allowFreeFormInput }.forEach { putCharSequence(it.resultKey, words) } }
            RemoteInput.addResultsToIntent(inputs, fill, results)
            RemoteInput.setResultsSource(fill, RemoteInput.SOURCE_FREE_FORM_INPUT)
            return send(action.actionIntent, context, fill)
        }
    }
}
