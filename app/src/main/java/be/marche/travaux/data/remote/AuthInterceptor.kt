package be.marche.travaux.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/** Where the interceptor finds the token, and whom it tells that the server refused it. */
interface TokenSource {
    val token: String?

    fun onTokenRejected(token: String)
}

class AuthInterceptor(private val tokens: TokenSource) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokens.token
        val request = chain.request().newBuilder().header("Accept", "application/json")
        if (token != null) request.header("Authorization", "Bearer $token")

        val response = chain.proceed(request.build())
        if (response.code == 401 && token != null) tokens.onTokenRejected(token)
        return response
    }
}
