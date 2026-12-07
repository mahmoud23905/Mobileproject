package com.example.neuroguard

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity

class LlmAgentActivity : AppCompatActivity() {

    private lateinit var btnPatientMode: Button
    private lateinit var btnClinicMode: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_llm_agent)

        btnPatientMode = findViewById(R.id.btnPatientMode)
        btnClinicMode = findViewById(R.id.btnClinicMode)

        btnPatientMode.setOnClickListener {
            val intent = Intent(this, PatientLlmActivity::class.java)
            startActivity(intent)
        }

        btnClinicMode.setOnClickListener {
            val intent = Intent(this, ClinicLlmActivity::class.java)
            startActivity(intent)
        }
    }
}
