package com.holosign.model

data class User(
    var uid: String? = null,
    var name: String? = null,
    var email: String? = null,
    var phone: String? = null,
    var status: String? = null,
    var about: String? = null,
    var profilePictureUrl: String? = null
)
