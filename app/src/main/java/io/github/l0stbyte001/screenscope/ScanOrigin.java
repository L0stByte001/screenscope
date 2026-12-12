package io.github.l0stbyte001.screenscope;

enum ScanOrigin {
    CENTER(.5f), LEFT(0f), RIGHT(1f);

    static final ScanOrigin FINAL=RIGHT;
    final float x;

    ScanOrigin(float x) { this.x=x; }
}
