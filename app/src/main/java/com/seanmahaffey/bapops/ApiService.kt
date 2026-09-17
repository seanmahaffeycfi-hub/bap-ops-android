package com.seanmahaffey.bapops

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface ApiService {
    @POST("api/expenses/")
    suspend fun postExpense(@Body expense: ExpenseApiPayload): Response<ExpenseApiPayload>

    @POST("api/donations/")
    suspend fun postDonation(@Body donation: DonationApiPayload): Response<DonationApiPayload>

    @POST("api/vase-activity/")
    suspend fun postVaseActivity(@Body vaseActivity: VaseActivityApiPayload): Response<VaseActivityApiResponse>

    @PATCH("api/vase-activity/{id}/")
    suspend fun patchVaseActivity(@Path("id") id: Long, @Body vaseActivity: VaseActivityApiPayload): Response<VaseActivityApiResponse>

    @POST("api/mileage/")
    suspend fun postMileageEntry(@Body entry: MileageEntryApiPayload): Response<MileageEntryApiPayload>
}