package com.seanmahaffey.bapops

data class VaseActivityApiPayload(
    val date: String,
    val location: String,
    val poc_name: String,
    val poc_phone: String,
    val poc_email: String,
    val address: String,
    val delivered: Int,
    val returned: Int,
    val notes: String
)

// Separate from the outbound payload because the server assigns `id`
// (and computes `missing`) — needed so a create response can be stored
// as the local row's remoteId for later PATCHes.
data class VaseActivityApiResponse(
    val id: Long,
    val date: String,
    val location: String,
    val poc_name: String,
    val poc_phone: String,
    val poc_email: String,
    val address: String,
    val delivered: Int,
    val returned: Int,
    val notes: String,
    val missing: Int
)
