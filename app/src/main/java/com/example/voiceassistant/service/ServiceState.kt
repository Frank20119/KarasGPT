package com.example.voiceassistant.service

sealed class ServiceState {
    object Idle : ServiceState()
    object AlwaysListening : ServiceState()
    object Recognizing : ServiceState()
    object Generating : ServiceState()
    object Speaking : ServiceState()
}
