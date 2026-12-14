package com.idimus.sevenmixer;

interface IMixerEngine {
    // Shizuku calls this code to stop a user service.
    void destroy() = 16777114;

    int version() = 1;

    // Keys are "nav" or "uid:<uid>"; levels are linear gains 0..1. Replaces the whole map.
    void setLevels(in String[] keys, in float[] gains) = 2;

    // One line per player: piid,uid,usage,state,appliedGain
    String players() = 3;

    String status() = 4;

    // Adds or removes a flattened component in the enabled accessibility services, as the shell user.
    void setAccessibility(String component, boolean on) = 5;
}
