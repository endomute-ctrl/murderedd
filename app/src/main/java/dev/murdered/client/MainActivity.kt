package dev.murdered.client

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val status = try {
            System.loadLibrary("murdered")
            "Murdered Client\nnative: OK"
        } catch (t: Throwable) {
            "Murdered Client\nnative ERROR:\n" + t.toString()
        }

        val tv = TextView(this)
        tv.text = status
        tv.setTextColor(Color.WHITE)
        tv.setBackgroundColor(Color.BLACK)
        tv.textSize = 18f
        tv.setPadding(48, 96, 48, 48)
        setContentView(tv)
    }
}