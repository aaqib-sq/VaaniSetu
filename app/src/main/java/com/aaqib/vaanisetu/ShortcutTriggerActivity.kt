package com.aaqib.vaanisetu

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.aaqib.vaanisetu.accessibility.VaaniAccessibilityService

/**
 * Bina UI ke trigger — notification ya Quick Settings tile se khulta hai,
 * mic toggle karta hai aur turant band ho jata hai. Recents mein nahi dikhta.
 * Accessibility band ho to MainActivity kholkar OK popup dikhata hai.
 */
class ShortcutTriggerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!VaaniAccessibilityService.isEnabled(this)) {
            val intent = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("show_a11y_dialog", true)
            startActivity(intent)
        } else {
            // Smart toggle — band ho to shuru karo, sun raha ho to turant band karo.
            VaaniAccessibilityService.toggleListeningFromExternal()
        }
        finish()
    }
}
