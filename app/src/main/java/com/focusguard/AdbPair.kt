package com.focusguard

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.sun.security.x509.*
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.android.AdbMdns
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.Date
import kotlin.concurrent.thread

class Adb : AbsAdbConnectionManager() {
    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val cert: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        val algorithm = "SHA512withRSA"
        val name = X500Name("CN=FocusGuard")
        val info = X509CertInfo()
        info.set("version", CertificateVersion(2))
        info.set("serialNumber", CertificateSerialNumber(1))
        info.set("algorithmID", CertificateAlgorithmId(AlgorithmId.get(algorithm)))
        info.set("subject", CertificateSubjectName(name))
        info.set("issuer", CertificateIssuerName(name))
        info.set("key", CertificateX509Key(pair.public))
        info.set("validity", CertificateValidity(
            Date(), Date(System.currentTimeMillis() + 86_400_000)))
        cert = X509CertImpl(info).apply { sign(pair.private, algorithm) }
    }

    override fun getPrivateKey(): PrivateKey = pair.private
    override fun getCertificate(): Certificate = cert
    override fun getDeviceName() = "FocusGuard"
}

class PairService : Service() {
    private var mdns: AdbMdns? = null
    @Volatile private var host = ""
    @Volatile private var port = 0
    @Volatile private var busy = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("pair", "Pairing", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun build(text: String, input: Boolean): Notification {
        val b = Notification.Builder(this, "pair")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Pairing FocusGuard")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(!input)
        if (input) {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val send = PendingIntent.getForegroundService(this, 1,
                Intent(this, PairService::class.java).setAction("CODE"), flags)
            b.addAction(Notification.Action.Builder(null, "MASUKKAN KODE", send)
                .addRemoteInput(RemoteInput.Builder("code").setLabel("6 digit").build())
                .build())
        }
        return b.build()
    }

    private fun update(text: String, input: Boolean) =
        getSystemService(NotificationManager::class.java).notify(2, build(text, input))

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val n = build("Buka Debugging nirkabel > Pasangkan dengan kode. Jangan tutup layarnya.",
            port != 0)
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(2, n)

        val code = i?.let { RemoteInput.getResultsFromIntent(it) }
            ?.getCharSequence("code")?.toString()?.trim()
        if (code != null) connect(code) else discover()
        return START_NOT_STICKY
    }

    private fun discover() {
        mdns?.stop()
        port = 0
        mdns = AdbMdns(this, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { address, p ->
            if (address != null && p > 0) {
                host = address.hostAddress ?: ""
                port = p
                update("Pairing ditemukan. Ketik kode 6 digit di sini.", true)
            }
        }.also { it.start() }
    }

    private fun connect(code: String) {
        if (busy) return
        busy = true
        update("Menghubungkan...", false)
        thread {
            try {
                Adb().use { adb ->
                    check(adb.pair(host, port, code)) { "Kode ditolak" }
                    adb.connectTls(applicationContext, 15_000)
                    check(adb.isConnected) { "Tidak bisa terhubung" }
                    adb.openStream("shell:pm grant $packageName " +
                        "android.permission.WRITE_SECURE_SETTINGS").use { s ->
                        runCatching { s.openInputStream().readBytes() }
                    }
                }
                Thread.sleep(1000)
                check(Guard.granted(this)) { "Izin ditolak sistem" }
                Guard.restore(this)
                update("Berhasil. Izin sudah diberikan.", false)
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            } catch (e: Throwable) {
                update("Gagal: ${e.message}. Buka kode pairing baru lalu coba lagi.", true)
            } finally {
                busy = false
            }
        }
    }

    override fun onDestroy() {
        mdns?.stop()
        super.onDestroy()
    }
}
