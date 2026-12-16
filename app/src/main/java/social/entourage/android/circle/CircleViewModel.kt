package social.entourage.android.circle

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import social.entourage.android.EntourageApplication
import social.entourage.android.api.model.Circle
import social.entourage.android.api.model.CircleResponse

sealed interface CircleUiState {
    data object Loading : CircleUiState
    data object Error : CircleUiState
    data class Loaded(val circle: Circle) : CircleUiState
}

class CircleViewModel : ViewModel() {
    var state by mutableStateOf<CircleUiState>(CircleUiState.Loading)
        private set

    fun load() {
        state = CircleUiState.Loading
        EntourageApplication.get().apiModule.userRequest.getCircle()
            .enqueue(object : Callback<CircleResponse> {
                override fun onResponse(call: Call<CircleResponse>, response: Response<CircleResponse>) {
                    val circle = response.body()?.circle
                    state = if (response.isSuccessful && circle != null) CircleUiState.Loaded(circle) else CircleUiState.Error
                }

                override fun onFailure(call: Call<CircleResponse>, t: Throwable) {
                    state = CircleUiState.Error
                }
            })
    }
}
