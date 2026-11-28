package com.aaqib.vaanisetu

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.aaqib.vaanisetu.accessibility.VaaniAccessibilityService

/**
 * Bina UI ke trigger — notification ya Quick Settings tile se khulta hai,
 * mic chalu karta hai aur turant band ho jata hai. Recents mein nahi dikhta.
 */
class ShortcutTriggerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Smart toggle — band ho to shuru karo, sun raha ho to turant band karo.
        VaaniAccessibilityService.toggleListeningFromExternal()
        finish()
    }
}
