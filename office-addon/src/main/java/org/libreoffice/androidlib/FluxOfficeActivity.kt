package org.libreoffice.androidlib

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Signature-protected entry point into the actual upstream editor activity.
 * Only the explicitly granted writable Flux library URI is accepted.
 */
class FluxOfficeActivity: Activity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        val authority=if(packageName.endsWith(".preview"))"com.flux.docs.preview.files" else "com.flux.docs.files"
        val data=intent?.data
        val write=intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION !=0
        if(data==null||data.scheme!="content"||data.authority!=authority||!write){
            Toast.makeText(this,"Open a writable library copy from Flux Docs.",Toast.LENGTH_LONG).show()
            finish()
            return
        }
        // Copy the grant flags and ClipData to the private upstream activity.
        val launch=Intent(Intent.ACTION_EDIT,data,this,LOActivity::class.java)
            .setDataAndType(data,intent.type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        launch.clipData=intent.clipData
        launch.putExtra("fluxTitle",intent.getStringExtra("fluxTitle")?.take(160))
        launch.putExtra("fluxDirectEdit",intent.getBooleanExtra("fluxDirectEdit",false))
        if(intent.hasExtra("fluxDark"))launch.putExtra("fluxDark",intent.getBooleanExtra("fluxDark",false))
        for(key in listOf("fluxSurface","fluxContainer","fluxContainerHigh","fluxOnSurface","fluxOnMuted","fluxPrimary","fluxOnPrimary","fluxPrimaryContainer","fluxOnPrimaryContainer","fluxOutline")){
            if(intent.hasExtra(key))launch.putExtra(key,intent.getIntExtra(key,0))
        }
        startActivity(launch)
        finish()
    }
}
