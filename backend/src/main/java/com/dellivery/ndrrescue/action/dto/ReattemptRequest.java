package com.dellivery.ndrrescue.action.dto;

public record ReattemptRequest(
        String date,
        String slot,
        String note
) {
}
