package app.kawaii95.launcher.util

import android.content.Context
import app.kawaii95.launcher.R
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * HTTPS for the weather (open-meteo.com, whose certificates come from Let's Encrypt).
 *
 * Android before 7.1.1 doesn't trust Let's Encrypt's ISRG Root X1, and older versions may not
 * trust ISRG Root X2 either. So a certificate the phone's own roots reject is checked once more
 * against those two roots, bundled in res/raw (copied from macOS's system roots; SHA-256
 * 96:BC:EC:06… for X1, 69:72:9B:8E… for X2). The phone's roots are always tried first, and
 * hostname checking is unchanged.
 */
object Tls {
    @Volatile private var cached: SSLSocketFactory? = null

    fun socketFactory(context: Context): SSLSocketFactory =
        cached ?: synchronized(this) { cached ?: build(context.applicationContext).also { cached = it } }

    private fun build(context: Context): SSLSocketFactory {
        val cf = CertificateFactory.getInstance("X.509")
        val roots = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            listOf(R.raw.isrg_root_x1, R.raw.isrg_root_x2).forEachIndexed { i, res ->
                setCertificateEntry("isrg$i", context.resources.openRawResource(res).use { cf.generateCertificate(it) })
            }
        }
        val system = trustManager(null)
        val bundled = trustManager(roots)
        val combined = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
                system.checkClientTrusted(chain, authType)

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                try {
                    system.checkServerTrusted(chain, authType)
                } catch (e: CertificateException) {
                    bundled.checkServerTrusted(chain, authType)
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers + bundled.acceptedIssuers
        }
        return SSLContext.getInstance("TLS").apply { init(null, arrayOf(combined), null) }.socketFactory
    }

    private fun trustManager(store: KeyStore?): X509TrustManager =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(store) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()
}
