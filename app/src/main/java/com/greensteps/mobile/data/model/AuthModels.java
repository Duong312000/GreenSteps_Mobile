package com.greensteps.mobile.data.model;

public final class AuthModels {

    public static class LoginRequest {
        public String identifier;
        public String password;

        public LoginRequest(String identifier, String password) {
            this.identifier = identifier;
            this.password = password;
        }
    }

    public static class RegisterRequest {
        public String username;
        public String email;
        public String password;
        public String fullname;
        public String phone;

        public RegisterRequest(String username, String email, String password, String fullname, String phone) {
            this.username = username;
            this.email = email;
            this.password = password;
            this.fullname = fullname;
            this.phone = phone;
        }
    }

    public static class VerifyOtpRequest {
        public String email;
        public String otp;

        public VerifyOtpRequest(String email, String otp) {
            this.email = email;
            this.otp = otp;
        }
    }

    public static class UserDto {
        public String id;
        public String username;
        public String email;
        public String fullname;
        public String phone;
        public String role;
        public String dob;
        public String gender;
        public String address;
        @com.google.gson.annotations.SerializedName(value = "avatarUrl", alternate = {"avatar"})
        public String avatarUrl;
    }

    public static class AuthResponse {
        public boolean success;
        public String message;
        public String token;
        public UserDto user;
        public boolean verificationRequired;
        public String email;
    }

    public static class ProfileResponse {
        public boolean success;
        public String message;
        public UserDto user;
    }
}
