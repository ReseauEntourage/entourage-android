package social.entourage.android.api

import social.entourage.android.tools.utils.toAsciiDigits
import android.annotation.SuppressLint
import androidx.collection.ArrayMap
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import social.entourage.android.EntourageApplication
import social.entourage.android.R
import social.entourage.android.api.model.Partner
import social.entourage.android.api.model.PartnerCreateBody
import social.entourage.android.api.model.PartnerCreateWrapper
import social.entourage.android.api.model.PartnerResponse
import social.entourage.android.api.model.User
import social.entourage.android.api.request.EventWeekAverageResponse
import social.entourage.android.api.request.EventsRequest
import social.entourage.android.api.request.LoginRequest
import social.entourage.android.api.request.LoginResponse
import social.entourage.android.api.request.LoginWrapper
import social.entourage.android.api.request.PartnersResponse
import social.entourage.android.api.request.UserRequest
import social.entourage.android.api.request.UserResponse
import social.entourage.android.authentication.AuthenticationController
import timber.log.Timber
import java.io.File
import java.io.IOException

/**
 * Created by Jr on 11/05/2020.
 */
class OnboardingAPI {

    private val authenticationController: AuthenticationController =
        EntourageApplication.get().authenticationController

    private val onboardingService: UserRequest
        get() = EntourageApplication.get().apiModule.userRequest

    private val loginService: LoginRequest
        get() = EntourageApplication.get().apiModule.loginRequest

    private val eventsService: EventsRequest
        get() = EntourageApplication.get().apiModule.eventsRequest

    /**********************
     * Create user
     */
    fun createUser(
        tempUser: User,
        hasConsent: Boolean,
        discoverySource: String?,
        companyId: String?,
        eventId: String?,
        listener: (isOK: Boolean, error: String?) -> Unit
    ) {
        val user: MutableMap<String, Any> = ArrayMap()

        val phone = tempUser.phone?.trim().orEmpty()
        val firstName = tempUser.firstName?.trim().orEmpty()
        val lastName = tempUser.lastName?.trim().orEmpty()

        user["phone"] = phone
        user["first_name"] = firstName
        user["last_name"] = lastName

        val email = tempUser.email?.trim()
        if (!email.isNullOrEmpty()) user["email"] = email

        user["newsletter_subscription"] = hasConsent

        val gender = tempUser.gender?.trim()
        if (!gender.isNullOrEmpty()) user["gender"] = gender

        val birthdate = tempUser.birthday?.trim()
        if (!birthdate.isNullOrEmpty()) user["birthdate"] = birthdate

        val ds = discoverySource?.trim()
        if (!ds.isNullOrEmpty()) user["discovery_source"] = ds

        val cid = companyId?.trim()
        if (!cid.isNullOrEmpty()) user["sf_entreprise_id"] = cid

        val eid = eventId?.trim()
        if (!eid.isNullOrEmpty()) user["sf_campaign_id"] = eid

        val request = ArrayMap<String, Any>()
        request["user"] = user

        val call = onboardingService.registerUser(request)
        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    Timber.d("Response ok create user ?")
                    listener(true, null)
                } else {
                    val errorString = response.errorBody()?.string()
                    Timber.d("Response nok create user error : $errorString")
                    listener(false, errorString)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }

    fun getEventsWeekAverage(
        latitude: Double,
        longitude: Double,
        travelDistance: Int,
        listener: (isOK: Boolean, average: Float?) -> Unit
    ) {
        eventsService.getEventsWeekAverage(latitude, longitude, travelDistance).enqueue(object : Callback<EventWeekAverageResponse> {
            override fun onResponse(
                call: Call<EventWeekAverageResponse>,
                response: Response<EventWeekAverageResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body()?.average)
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<EventWeekAverageResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }


    /**********************
     * Login
     */
    fun login(
        phoneNumber: String,
        smsCode: String,
        listener: (isOK: Boolean, loginResponse: LoginResponse?, error: String?) -> Unit
    ) {
        // Code tapé au clavier arabe (١٢٣…) : converti en 0-9, sinon le serveur le refuse.
        val smsCode = smsCode.toAsciiDigits()
        val phoneNumber = phoneNumber.toAsciiDigits()
        loginService.login(LoginWrapper(phoneNumber, smsCode))
            .enqueue(object : Callback<LoginResponse> {
                override fun onResponse(call: Call<LoginResponse>, response: Response<LoginResponse>) {
                    if (response.isSuccessful) {
                        response.body()?.user?.let {
                            authenticationController.saveUser(it)
                            authenticationController.saveUserPhoneAndCode(phoneNumber, smsCode)
                        }

                        listener(true,response.body(),null)
                    } else {
                        val errorString = response.errorBody()?.string()
                        listener(false,null,errorString)
                    }
                }

                override fun onFailure(call: Call<LoginResponse>, t: Throwable) {
                    listener(false,null,null)
                }
            })
    }

    fun syncLogin(phoneNumber: String, smsCode: String, listener: (isOK: Boolean, loginResponse: LoginResponse?, error: String?) -> Unit) {
        val smsCode = smsCode.toAsciiDigits()
        val phoneNumber = phoneNumber.toAsciiDigits()
        val response = loginService.login(LoginWrapper(phoneNumber, smsCode))
            .execute()
        if (response.isSuccessful) {
            response.body()?.user?.let {
                authenticationController.saveUser(it)
                authenticationController.saveUserPhoneAndCode(phoneNumber, smsCode)
            }

            listener(true,response.body(),null)
        } else {
            val errorString = response.errorBody()?.string()
            listener(false,null,errorString)
        }
    }

    /**********************
     * Send code
     */
    fun requestNewCode(
        phone: String,
        listener: (isOK: Boolean, loginResponse: UserResponse?, error: String?) -> Unit
    ) {
        val user: MutableMap<String, String> = ArrayMap()
        user["phone"] = phone

        val code: MutableMap<String, String> = ArrayMap()
        code["action"] = "regenerate"

        val request = ArrayMap<String, Any>()
        request["user"] = user
        request["code"] = code

        val call: Call<UserResponse> = onboardingService.regenerateSecretCode(request)
        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body(), null)
                } else {
                    val error = ApiError.fromResponse(response)
                    listener(false, null, error.code)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null, null)
            }
        })
    }

    /**********************
     * user
     */
    fun updateAddress(
        userAddress: User.Address,
        isSecondary: Boolean,
        listener: (isOK: Boolean, userResponse: UserResponse?) -> Unit
    ) {

        val address: MutableMap<String, Any> = ArrayMap()
        if (userAddress.googlePlaceId.isNullOrEmpty()) {
            address["latitude"] = userAddress.latitude
            address["longitude"] = userAddress.longitude
            address["place_name"] = userAddress.displayAddress
        } else {
            userAddress.googlePlaceId?.let { address["google_place_id"] = it }
        }
        val request = ArrayMap<String, Any>()
        request["address"] = address

        val call: Call<UserResponse> = if (!isSecondary) {
            onboardingService.updatePrimaryAddressLocation(request)
        } else {
            onboardingService.updateSecondaryAddressLocation(request)
        }

        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body())
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }

    fun updateUser(
        email: String?,
        listener: (isOK: Boolean, userResponse: UserResponse?) -> Unit
    ) {

        val user = ArrayMap<String, Any>()
        if (email != null) {
            user["email"] = email
        } else {
            listener(false, null)
            return
        }

        val request = ArrayMap<String, Any>()
        request["user"] = user
        val call = onboardingService.updateUser(request)
        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body())
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }

    fun updateUserGoal(
        goalString: String,
        email: String?,
        hasConsent: Boolean?,
        gender: String?,
        birthday: String?,          // yyyy-MM-dd
        discoverySource: String?,   // clé ("entreprise", ...)
        companyId: String?,         // ID entreprise
        eventId: String?,           // ID event
        listener: (isOK: Boolean, userResponse: UserResponse?) -> Unit
    ) {
        val user = ArrayMap<String, Any>()
        user["goal"] = goalString

        hasConsent?.let { user["newsletter_subscription"] = it }
        email?.takeIf { it.isNotEmpty() }?.let { user["email"] = it }
        gender?.takeIf { it.isNotEmpty() }?.let { user["gender"] = it }
        birthday?.takeIf { it.isNotEmpty() }?.let { user["birthdate"] = it }

        discoverySource?.takeIf { it.isNotEmpty() }?.let { user["discovery_source"] = it }
        companyId?.takeIf { it.isNotBlank() }?.let { user["sf_entreprise_id"] = it }
        eventId?.takeIf { it.isNotBlank() }?.let { user["sf_campaign_id"] = it }

        val request = ArrayMap<String, Any>()
        request["user"] = user

        val call = onboardingService.updateUser(request)
        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body())
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }

    fun updateTravelDistance(
        distance: Int,
        listener: (isOK: Boolean, userResponse: UserResponse?) -> Unit
    ) {
        val user = ArrayMap<String, Any>()
        user["travel_distance"] = distance

        val request = ArrayMap<String, Any>()
        request["user"] = user

        val call = onboardingService.updateUser(request)
        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body())
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }

    fun updateUserPhoto(
        avatarKey: String,
        listener: (isOK: Boolean, userResponse: UserResponse?) -> Unit
    ) {
        val user = ArrayMap<String, Any>()
        user["avatar_key"] = avatarKey
        val request = ArrayMap<String, Any>()
        request["user"] = user

        val call = onboardingService.updateUser(request)
        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body())
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }

    fun updateUserNames(
        firstname: String,
        lastname: String,
        listener: (isOK: Boolean, userResponse: UserResponse?) -> Unit
    ) {
        val user = ArrayMap<String, Any>()
        user["first_name"] = firstname
        user["last_name"] = lastname

        val request = ArrayMap<String, Any>()
        request["user"] = user
        val call = onboardingService.updateUser(request)
        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body())
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }

    fun getUser(
        userId: Int,
        listener: (isOK: Boolean, userResponse: UserResponse?) -> Unit
    ) {

        val call = onboardingService.getUser(userId.toString())
        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body())
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }

    /**********************
     * Upload Photo
     */
    fun uploadPhotoFile(
        presignedUrl: String,
        file: File,
        listener: (isOk: Boolean) -> Unit
    ) {
        val requestBody = file.asRequestBody("image/jpeg".toMediaTypeOrNull())
        val request = okhttp3.Request.Builder()
            .url(presignedUrl)
            .put(requestBody)
            .build()

        EntourageApplication.get().apiModule.okHttpClient.newCall(request)
            .enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: IOException) {
                    listener(false)
                }

                override fun onResponse(
                    call: okhttp3.Call,
                    response: okhttp3.Response
                ) {
                    listener(true)
                }
            })
    }

    /***********
     * Change phone
     */
    fun changePhone(
        oldPhone: String,
        newPhone: String,
        email: String,
        listener: (isOK: Int) -> Unit
    ) {

        val user: MutableMap<String, String> = ArrayMap()
        user["current_phone"] = oldPhone
        user["requested_phone"] = newPhone
        user["email"] = email

        val request = ArrayMap<String, Any>()
        request["user"] = user

        onboardingService.changePhone(request)
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(
                    call: Call<ResponseBody>,
                    response: Response<ResponseBody>
                ) {
                    if (response.isSuccessful) {
                        listener(R.string.login_change_phone_send_ok)
                    } else {
                        checkPhoneChangeError(response.errorBody()?.string() ?: "", listener)
                    }
                }

                override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                    checkPhoneChangeError("", listener)
                }
            })
    }

    private fun checkPhoneChangeError(
        errorBody: String,
        listener: (isOK: Int) -> Unit
    ) {
        listener(
            when {
                errorBody.contains("USER_NOT_FOUND") -> R.string.login_change_error_number_not_found
                errorBody.contains("USER_DELETED") -> R.string.login_change_error_number_deleted
                errorBody.contains("USER_BLOCKED") -> R.string.login_change_error_number_blocked
                errorBody.contains("IDENTICAL_PHONES") -> R.string.login_change_error_identical_number
                else -> R.string.login_change_error_generic
            }
        )
    }

    /**********************
     * Onboarding Asso
     */
    fun updateAssoInfos(
        asso: Partner?,
        listener: (isOK: Boolean, response: ResponseBody?) -> Unit
    ) {
        if (asso == null) {
            listener(false, null)
            return
        }

        val request = ArrayMap<String, Any>()

        // 1) Partner id (obligatoire pour join_request avec une asso existante)
        if (asso.id > 0) {
            request["partner_id"] = asso.id
        }

        // 2) Nom d'une nouvelle asso si c'est un cas "création via join_request"
        if (asso.isCreation) {
            asso.name?.takeIf { it.isNotBlank() }?.let { name ->
                request["new_partner_name"] = name
            }
        }

        // 3) Code postal : on l'envoie seulement s'il est non vide
        asso.postalCode
            ?.takeIf { it.isNotBlank() }
            ?.let { postalCode ->
                request["postal_code"] = postalCode
            }

        // 4) Partner role title : ***OBLIGATOIRE***
        //    - on prend d'abord la valeur fournie par le modèle
        //    - si vide, on met un fallback "Membre" pour satisfaire l'API
        val roleTitle = asso.userRoleTitle
            ?.takeIf { it.isNotBlank() }
            ?: "Membre"

        request["partner_role_title"] = roleTitle

        // 5) Appel API
        val call = onboardingService.updateAssoInfos(request)
        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body())
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                listener(false, null)
            }
        })
    }


    fun updateUserInterests(
        interest: ArrayList<String>,
        listener: (isOK: Boolean, userResponse: UserResponse?) -> Unit
    ) {

        val user = ArrayMap<String, Any>()
        user["interests"] = interest

        val request = ArrayMap<String, Any>()
        request["user"] = user
        val call = onboardingService.updateUser(request)
        call.enqueue(object : Callback<UserResponse> {
            override fun onResponse(
                call: Call<UserResponse>,
                response: Response<UserResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body())
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<UserResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }

    fun getAssociationsList(
        listener: (arrayAssociations: ArrayList<Partner>?) -> Unit
    ) {
        val request = EntourageApplication.get().apiModule.partnerRequest
        request.allPartners.enqueue(object : Callback<PartnersResponse> {
            override fun onResponse(
                call: Call<PartnersResponse>,
                response: Response<PartnersResponse>
            ) {
                if (response.isSuccessful) {
                    val arrayPartners = ArrayList<Partner>()
                    response.body()?.partners?.let { arrayPartners.addAll(it) }
                    listener(arrayPartners)
                } else {
                    listener(null)
                }
            }

            override fun onFailure(call: Call<PartnersResponse>, t: Throwable) {
                listener(null)
            }
        })
    }

    fun createPartner(
        name: String,
        address: String?,
        latitude: Double?,
        longitude: Double?,
        listener: (isOK: Boolean, partner: Partner?) -> Unit
    ) {
        val body = PartnerCreateBody(
            name = name,
            description = name, // tu peux raffiner plus tard
            address = address,
            latitude = latitude,
            longitude = longitude,
            staff = true
        )
        val wrapper = PartnerCreateWrapper(body)

        val request = EntourageApplication.get().apiModule.partnerRequest
        request.createPartner(wrapper).enqueue(object : Callback<PartnerResponse> {
            override fun onResponse(
                call: Call<PartnerResponse>,
                response: Response<PartnerResponse>
            ) {
                if (response.isSuccessful) {
                    listener(true, response.body()?.partner)
                } else {
                    listener(false, null)
                }
            }

            override fun onFailure(call: Call<PartnerResponse>, t: Throwable) {
                listener(false, null)
            }
        })
    }


    companion object {
        @SuppressLint("StaticFieldLeak")
        private var instance: OnboardingAPI? = null

        @Synchronized
        fun getInstance(): OnboardingAPI {
            return instance ?: OnboardingAPI().also { instance = it }
        }
    }
}
