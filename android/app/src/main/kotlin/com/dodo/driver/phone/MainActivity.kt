package com.dodo.driver.phone

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.dodo.driver.Address
import com.dodo.driver.R
import com.dodo.driver.RefusedException
import com.dodo.driver.SignedOutException
import com.dodo.driver.readAddress
import com.dodo.driver.server
import java.io.IOException
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Signs the driver in, once for the phone and the car. Then shows the drivers' web app. */
class MainActivity : ComponentActivity() {

    private val web by lazy { findViewById<WebView>(R.id.web) }
    private val offline by lazy { findViewById<View>(R.id.offline) }
    private val signIn by lazy { findViewById<View>(R.id.sign_in) }
    private val answer by lazy { findViewById<TextView>(R.id.answer) }
    private val submit by lazy { findViewById<Button>(R.id.submit) }

    /** Gives the web app its token before any of its own code runs. */
    private var starter: ScriptHandler? = null
    private var listensTo: String? = null
    private val askForLocation = registerForActivityResult(RequestMultiplePermissions()) {
        // Without it the lots are only not sorted by distance.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { root, insets ->
            val taken = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            root.updatePadding(taken.left, taken.top, taken.right, taken.bottom)
            WindowInsetsCompat.CONSUMED
        }
        prepareWeb()
        submit.setOnClickListener { signIn() }
        findViewById<EditText>(R.id.password).setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_DONE).also { if (it) signIn() }
        }
        findViewById<View>(R.id.retry).setOnClickListener { openApp() }
        if (server.isSignedIn) openApp() else askToSignIn()
    }

    private fun askToSignIn() {
        show(signIn)
        val address = findViewById<EditText>(R.id.server)
        if (address.text.isEmpty()) address.setText(server.address)
    }

    private fun signIn() {
        val address = when (val read = readAddress(textOf(R.id.server))) {
            is Address.Good -> read.url
            Address.Wrong -> return answer.setText(R.string.wrong_address)
            Address.NeedsHttps -> return answer.setText(R.string.needs_https)
        }
        answer.text = ""
        submit.isEnabled = false
        lifecycleScope.launch {
            try {
                server.signIn(address, textOf(R.id.email).trim(), textOf(R.id.password))
                findViewById<EditText>(R.id.password).text.clear()
                askForLocation.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
                openApp()
            } catch (_: IOException) {
                answer.setText(R.string.no_connection)
            } catch (error: RefusedException) {
                answer.setText(when (error.status) {
                    401 -> R.string.wrong_password
                    409 -> R.string.drivers_only
                    else -> R.string.went_wrong
                })
            } finally {
                submit.isEnabled = true
            }
        }
    }

    private fun openApp() {
        lifecycleScope.launch {
            val token = try {
                server.freshToken()
            } catch (_: SignedOutException) {
                return@launch askToSignIn()
            } catch (_: IOException) {
                // The web app still has the last data and its own token.
                null
            } catch (_: RefusedException) {
                null
            }
            val address = server.address ?: return@launch askToSignIn()
            connect(address, token)
            show(web)
            web.loadUrl("$address/app/")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun prepareWeb() {
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = false
        web.webViewClient = object : WebViewClient() {

            /** Only dodo opens here. Everything else goes to the browser. */
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val address = server.address
                if (address != null && request.url.toString().startsWith("$address/")) return false
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                } catch (_: ActivityNotFoundException) {
                }
                return true
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) show(offline)
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.isVisible && web.canGoBack()) web.goBack() else finish()
            }
        })
    }

    /** Both ways are open only to pages from dodo's own address. Without them the web app asks for a password itself. */
    @SuppressLint("RequiresFeature")
    private fun connect(address: String, token: String?) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            || !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        val origin = setOf(address)
        if (listensTo != address) {
            if (listensTo != null) WebViewCompat.removeWebMessageListener(web, "dodoPhone")
            WebViewCompat.addWebMessageListener(web, "dodoPhone", origin) { _, message, _, isMainFrame, _ ->
                if (isMainFrame) hear(message.data)
            }
            listensTo = address
        }
        starter?.remove()
        val keepToken = token?.let { "localStorage.setItem('dodo.token', ${JSONObject.quote(it)});" }.orEmpty()
        starter = WebViewCompat.addDocumentStartJavaScript(web, """
            $keepToken
            window.dodoShell = {
              signedOut: () => dodoPhone.postMessage('signedOut'),
              expired: () => dodoPhone.postMessage('expired'),
            };""".trimIndent(), origin)
    }

    /** See app.js. */
    private fun hear(message: String?) {
        when (message) {
            "signedOut" -> {
                askToSignIn()
                lifecycleScope.launch { server.signOut() }
            }
            "expired" -> openApp()
        }
    }

    private fun show(view: View) {
        listOf(web, offline, signIn).forEach { it.isVisible = it === view }
    }

    private fun textOf(id: Int) = findViewById<EditText>(id).text.toString()
}
