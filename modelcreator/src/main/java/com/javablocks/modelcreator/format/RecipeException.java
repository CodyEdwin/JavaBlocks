package com.javablocks.modelcreator.format;

/** Thrown when recipe JSON cannot be parsed or fails validation. */
public class RecipeException extends RuntimeException {
    public RecipeException(String message) {
        super(message);
    }

    public RecipeException(String message, Throwable cause) {
        super(message, cause);
    }
}
