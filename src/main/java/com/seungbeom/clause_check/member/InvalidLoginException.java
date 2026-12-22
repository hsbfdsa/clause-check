package com.seungbeom.clause_check.member;

public class InvalidLoginException extends RuntimeException {
    public InvalidLoginException(String message) { super(message); }
}
