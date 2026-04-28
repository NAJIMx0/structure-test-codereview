package com.codereview.auth.service.impl;

import com.codereview.auth.dao.mongo.UserRepository;
import com.codereview.auth.dto.response.AuthResponse;
import com.codereview.auth.dto.response.UserResponse;
import com.codereview.auth.exception.UserNotFoundException;
import com.codereview.auth.model.User;
import com.codereview.auth.security.JwtTokenProvider;
import com.codereview.auth.service.UserService;
import com.google.firebase.auth.FirebaseToken;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor   // Lombok generates constructor injection for all final fields
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Value("${app.jwt.expiration-ms}")
    private long jwtExpirationMs;

    /**
     * The core "login with Firebase" flow.
     *
     * Step-by-step:
     * 1. Extract uid, email, name, picture from the verified Firebase token.
     * 2. Try to find an existing user in MongoDB by their Firebase UID (_id).
     * 3. If found → update mutable fields (name, avatar) in case they changed.
     * 4. If not found → create a new User document.
     * 5. Save to MongoDB.
     * 6. Generate our internal JWT.
     * 7. Return AuthResponse.
     */
    @Override
    public AuthResponse loginOrRegister(FirebaseToken firebaseToken) {
        String uid      = firebaseToken.getUid();
        String email    = firebaseToken.getEmail();
        String name     = firebaseToken.getName();
        String picture  = firebaseToken.getPicture();
        String provider = extractProvider(firebaseToken);

        log.info("Firebase login: uid={} email={} provider={}", uid, email, provider);

        // Find existing user or create a new one (upsert pattern)
        User user = userRepository.findById(uid)
                .map(existing -> updateExistingUser(existing, name, picture))
                .orElseGet(() -> createNewUser(uid, email, name, picture, provider));

        User savedUser = userRepository.save(user);
        log.info("User saved: id={} email={}", savedUser.getId(), savedUser.getEmail());

        // Generate our internal JWT — this is what the frontend will use from now on
        String jwt = jwtTokenProvider.generateToken(savedUser);

        return AuthResponse.builder()
                .accessToken(jwt)
                .tokenType("Bearer")
                .expiresIn(jwtExpirationMs)
                .userId(savedUser.getId())
                .email(savedUser.getEmail())
                .displayName(savedUser.getDisplayName())
                .avatarUrl(savedUser.getAvatarUrl())
                .roles(savedUser.getRoles())
                .build();
    }

    @Override
    public UserResponse findById(String userId) {
        return userRepository.findById(userId)
                .map(this::toResponse)
                .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
    }

    @Override
    public UserResponse findByGithubLogin(String githubLogin) {
        return userRepository.findByGithubLogin(githubLogin)
                .map(this::toResponse)
                .orElseThrow(() -> new UserNotFoundException(
                        "No user found with GitHub login: " + githubLogin));
    }

    @Override
    public List<UserResponse> findAll() {
        return userRepository.findAll()
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public void saveGithubToken(String userId, String encryptedToken, String githubLogin) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
        user.setGithubAccessToken(encryptedToken);
        user.setGithubLogin(githubLogin);
        userRepository.save(user);
        log.info("GitHub token saved for user: {}", userId);
    }

    @Override
    public UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .displayName(user.getDisplayName())
                .avatarUrl(user.getAvatarUrl())
                .provider(user.getProvider())
                .githubLogin(user.getGithubLogin())
                .roles(user.getRoles())
                .active(user.isActive())
                .createdAt(user.getCreatedAt())
                .build();
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private User createNewUser(String uid, String email, String name,
                               String picture, String provider) {
        log.info("Creating new user: uid={}", uid);
        return User.builder()
                .id(uid)
                .email(email)
                .displayName(name)
                .avatarUrl(picture)
                .provider(provider)
                .roles(Set.of("ROLE_DEVELOPER"))
                .active(true)
                .build();
    }

    private User updateExistingUser(User existing, String name, String picture) {
        log.debug("Updating existing user: id={}", existing.getId());
        existing.setDisplayName(name);
        existing.setAvatarUrl(picture);
        return existing;
    }

    /**
     * Firebase stores provider info in the token's sign_in_provider claim.
     * Examples: "google.com", "github.com", "password"
     */
    private String extractProvider(FirebaseToken token) {
        Object signInProvider = token.getClaims().get("firebase");
        if (signInProvider instanceof java.util.Map<?, ?> firebaseClaim) {
            Object provider = firebaseClaim.get("sign_in_provider");
            return provider != null ? provider.toString() : "unknown";
        }
        return "unknown";
    }
}
