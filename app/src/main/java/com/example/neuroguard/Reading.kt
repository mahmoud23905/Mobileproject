package com.example.neuroguard

import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName="readings") //specify the table
data class Reading(
    @PrimaryKey(autoGenerate=true) val id: Int=0,
    val heartrate: Int,
    val gsr: Float,
    val stresslevel: String,
    val timestamp: Long=System.currentTimeMillis(),
    val note: String="" //note if person is stressed or not
)