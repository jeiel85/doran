package com.jeiel85.doran.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.jeiel85.doran.R

/** 이 폰에서 만드는 알림. 금액·가맹점은 폰에서 복호화한 뒤에만 알림에 들어갑니다 (DECISIONS.md D-9). */
object Notifier {
    const val FAMILY = "family"
    const val ALLOWANCE = "allowance"
    const val BUDGET = "budget"
    const val RECURRING = "recurring"
    const val UPDATE = "update"
    const val SYSTEM = "system"
    const val STATUS = "status"
    const val EXTRA_TXN = "txnId"
    /** 알림의 '쓰기'를 눌러 새 내역 화면으로. */
    const val EXTRA_NEW = "newEntry"
    private const val STATUS_ID = 6001

    fun channels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(FAMILY, "가족 내역", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "다른 가족의 카드·계좌 내역이 들어오면 알려 줘요"
            },
            NotificationChannel(ALLOWANCE, "내 용돈", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "내 결제가 나만 보는 용돈으로 기록되면 남은 용돈과 함께 알려 줘요"
            },
            NotificationChannel(BUDGET, "예산", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "예산의 80%와 100%를 넘으면 알려 줘요"
            },
            NotificationChannel(RECURRING, "고정 수입·지출", NotificationManager.IMPORTANCE_LOW).apply {
                description = "고정지출·고정수입이 장부에 들어가면 알려 줘요"
            },
            NotificationChannel(UPDATE, "업데이트", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(SYSTEM, "연결·백업", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "새 기기가 연결되거나 백업할 때가 되면 알려 줘요"
            },
            // 늘 떠 있는 한 줄: 소리·진동 없이 알림창에만(상태 표시줄 아이콘도 숨김).
            NotificationChannel(STATUS, "오늘 지출 한 줄", NotificationManager.IMPORTANCE_MIN).apply {
                description = "알림창에 오늘 쓴 돈과 남은 예산을 늘 보여 주고, 눌러서 바로 기록해요"
                setShowBadge(false)
            },
        ))
    }

    private fun can(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun open(context: Context, txnId: String? = null, req: Int = 0): PendingIntent =
        PendingIntent.getActivity(context, req,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply { if (txnId != null) putExtra(EXTRA_TXN, txnId) },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun builder(context: Context, channel: String, title: String, text: String) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_doran)
            .setColor(0xFF2E7A62.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)

    @Suppress("MissingPermission")
    private fun post(context: Context, id: Int, n: NotificationCompat.Builder) {
        if (can(context)) NotificationManagerCompat.from(context).notify(id, n.build())
    }

    /**
     * 알림창에 늘 떠 있는 한 줄(비주얼 가계부 상단바 위젯): "오늘 15,000원 · 남은 예산 380,000원" + '쓰기'.
     * 잠금 화면에는 금액을 가린 "도너디"만 보입니다. 같은 id를 고쳐 쓰고 울리지 않습니다.
     */
    @Suppress("MissingPermission")
    fun status(context: Context, title: String, text: String) {
        if (!can(context)) return
        val write = PendingIntent.getActivity(context, STATUS_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(EXTRA_NEW, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, STATUS)
            .setSmallIcon(R.drawable.ic_stat_doran).setColor(0xFF2E7A62.toInt())
            .setContentTitle(title).setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(context, STATUS).setSmallIcon(R.drawable.ic_stat_doran).setContentTitle("도너디").build())
            .setContentIntent(open(context, req = STATUS_ID + 1))
            .addAction(0, "쓰기", write)
        NotificationManagerCompat.from(context).notify(STATUS_ID, n.build())
    }

    fun clearStatus(context: Context) = NotificationManagerCompat.from(context).cancel(STATUS_ID)

    /** 이미 띄운 용돈 알림 묶음([key])을 거둡니다: 그 안의 결제가 모두 옮긴 돈으로 바뀐 경우(D-26). */
    fun cancelAllowance(context: Context, key: String) = NotificationManagerCompat.from(context).cancel(key.hashCode())

    /** 용돈 알림 묶음([key])이 아직 알림 창에 떠 있는지. 사용자가 지운 알림을 고쳐 쓰며 다시 띄우지 않으려고 봅니다. */
    fun allowanceShown(context: Context, key: String): Boolean =
        runCatching { context.getSystemService(android.app.NotificationManager::class.java).activeNotifications.any { it.id == key.hashCode() } }
            .getOrDefault(false)

    /** "남편 · 현대카드 12,300원" / "스타벅스 · 이번 달 누적 523,000원" */
    fun familyTxn(context: Context, txnId: String, title: String, text: String) {
        post(context, txnId.hashCode(), builder(context, FAMILY, title, text)
            .setContentIntent(open(context, txnId, txnId.hashCode()))
            .setGroup("doran.family"))
    }

    /**
     * "용돈에서 9,900원 썼어요" / "구글플레이 · 토스뱅크 · 남은 용돈 240,100원".
     * 같은 [key](몇 분 안에 잇달아 온 결제 묶음)는 한 알림을 고쳐 쓰고, 고칠 때는 다시 울리지 않습니다(#15). 누르면 [txnId]를 엽니다.
     */
    fun allowanceTxn(context: Context, key: String, txnId: String, title: String, text: String) {
        post(context, key.hashCode(), builder(context, ALLOWANCE, title, text)
            .setContentIntent(open(context, txnId, key.hashCode()))
            .setOnlyAlertOnce(true)
            .setGroup("doran.allowance"))
    }

    fun budget(context: Context, key: String, title: String, text: String) =
        post(context, key.hashCode(), builder(context, BUDGET, title, text).setContentIntent(open(context)))

    fun recurring(context: Context, title: String, text: String) =
        post(context, 3001, builder(context, RECURRING, title, text).setContentIntent(open(context)))

    fun system(context: Context, id: Int, title: String, text: String) =
        post(context, id, builder(context, SYSTEM, title, text).setContentIntent(open(context)))

    /** Play 빌드: Play 스토어에 새 버전이 나왔어요 → 누르면 스토어의 도너디 페이지. */
    fun storeUpdate(context: Context, version: String, store: Intent) {
        val pi = PendingIntent.getActivity(context, 4003, store.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        post(context, 4003, builder(context, UPDATE, "도너디 ${com.jeiel85.doran.logic.Josa.iGa(version)} 나왔어요", "눌러서 Play 스토어에서 업데이트해요").setContentIntent(pi))
    }

    fun updateReady(context: Context, version: String, confirm: Intent) {
        val pi = PendingIntent.getActivity(context, 4001, confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        post(context, 4001, builder(context, UPDATE, "도너디 $version 설치 준비 완료", "눌러서 업데이트를 마쳐 주세요").setContentIntent(pi))
    }

    fun updated(context: Context, version: String) =
        post(context, 4002, builder(context, UPDATE, "도너디 ${com.jeiel85.doran.logic.Josa.ro(version)} 업데이트했어요", "새 버전을 써 보세요").setContentIntent(open(context)))
}
