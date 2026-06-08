package com.goldenhamster.whatif.exception;

public class InvalidSimulationPlaybackSpeedException extends BadRequestException {

    private static final String MESSAGE = "지원하지 않는 배속입니다.";

    public InvalidSimulationPlaybackSpeedException() {
        super(MESSAGE);
    }
}
