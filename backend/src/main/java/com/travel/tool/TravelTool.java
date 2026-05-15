package com.travel.tool;

public interface TravelTool<I, O> {

    String name();

    O call(I input);

    default String summarizeInput(I input) {
        return String.valueOf(input);
    }

    default String summarizeOutput(O output) {
        return String.valueOf(output);
    }
}
