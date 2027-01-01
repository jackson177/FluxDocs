package org.libreoffice.androidapp

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity

// Minimal host settings screen for the prototype, retaining upstream engine attribution.
class SettingsActivity: AppCompatActivity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val layout=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            setPadding(32,40,32,40)
        }
        layout.addView(TextView(this).apply{
            text="Flux Docs Office — prototype\nPowered by Collabora Office / LibreOffice\nMPL 2.0 and third-party notices included.\nLocal-only editing through Flux Docs."
            textSize=18f
        })
        layout.addView(Button(this).apply{text="Back";setOnClickListener{finish()}})
        setContentView(layout)
    }
}
