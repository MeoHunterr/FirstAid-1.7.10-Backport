package net.quetzi.morpheus.api;

public interface INewDayHandler {

    void startNewDay();

    String getName();

    boolean isEnabled();

    byte getByteValue();

    short getShortValue();

    int getIntValue();

    long getLongValue();

    float getFloatValue();

    double getDoubleValue();

    char getCharValue();
}
