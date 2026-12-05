package com.japl.devicelab

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.japl.devicelab.databinding.ActivityMainBinding

/** Single activity: the navigation graph hosts the scan and device screens. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ActivityMainBinding.inflate(layoutInflater).root)
    }
}
