package com.stlenden.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var pendingPickAfterPermission = false

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && pendingPickAfterPermission) {
                pendingPickAfterPermission = false
                launchContactPicker()
            } else {
                sendPickedContactsToJs("[]")
            }
        }

    private val contactPickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK || result.data?.data == null) {
                sendPickedContactsToJs("[]")
                return@registerForActivityResult
            }

            val uri: Uri = result.data!!.data!!
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )

            val arr = JSONArray()
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0) ?: ""
                    val phone = cursor.getString(1) ?: ""
                    val obj = JSONObject().apply {
                        put("name", name)
                        put("tel", JSONArray().put(phone))
                    }
                    arr.put(obj)
                }
            }
            sendPickedContactsToJs(arr.toString())
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        webView.webViewClient = WebViewClient()
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }

        webView.addJavascriptInterface(ContactBridge(), "AndroidContacts")
        webView.loadUrl("file:///android_asset/st-lenden-v18.html")
    }

    private fun launchContactPicker() {
        val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
        contactPickerLauncher.launch(intent)
    }

    private fun sendPickedContactsToJs(jsonArrayStr: String) {
        val escaped = JSONObject.quote(jsonArrayStr)
        runOnUiThread {
            webView.evaluateJavascript("window.onNativeContactPicked($escaped);", null)
        }
    }

    inner class ContactBridge {
        @JavascriptInterface
        fun pickContact() {
            runOnUiThread {
                val granted = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.READ_CONTACTS
                ) == PackageManager.PERMISSION_GRANTED

                if (granted) {
                    launchContactPicker()
                } else {
                    pendingPickAfterPermission = true
                    requestPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
            }
        }
    }
}
