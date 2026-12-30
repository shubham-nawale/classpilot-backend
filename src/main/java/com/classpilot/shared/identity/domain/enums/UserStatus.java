package com.classpilot.shared.identity.domain.enums;

public enum UserStatus {

    ACTIVE,//The account can authenticate, subject to other security check
    LOCKED,//Authentication is temporarily or administratively blocked.
    DISABLED //The account has been deactivated.

}