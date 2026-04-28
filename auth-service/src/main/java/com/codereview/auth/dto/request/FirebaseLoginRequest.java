package com.codereview.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * What the frontend sends AFTER a successful Firebase login.
 *
 * Flow:
 *   1. User clicks "Sign in with Google" (or GitHub) in React.
 *   2. Firebase SDK handles the OAuth dance entirely client-side.
 *   3. Firebase returns an ID token to the React app.
 *   4. React sends that ID token to our backend in this DTO.
 *   5. We verify it with Firebase Admin SDK, then create/update our user record.
 *   6. We issue our own internal JWT for all subsequent requests.
 *
 * Why issue our own JWT instead of using the Firebase token for everything?
 * - Our internal JWT can carry custom claims (roles, githubLogin, etc.)
 * - Our services don't need a Firebase dependency just to check auth.
 * - We control expiry, rotation, and revocation independently.
 */
@Data
public class FirebaseLoginRequest {

    /**
     * The Firebase ID token.
     * Obtained on the frontend with: firebase.auth().currentUser.getIdToken()
     */
    @NotBlank(message = "Firebase ID token is required")
    private String firebaseIdToken;
}
