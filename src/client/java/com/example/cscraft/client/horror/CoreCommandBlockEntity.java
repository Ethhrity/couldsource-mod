package com.example.cscraft.client.horror;

public class CoreCommandBlockEntity {

    public float spin;
    public float bob;

    public void step(float delta) {
        spin = (spin + delta * 1.35f) % 360.0f;
        bob = (bob + delta * 0.06f) % ((float) Math.PI * 2.0f);
    }
}