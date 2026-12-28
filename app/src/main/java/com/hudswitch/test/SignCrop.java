package com.hudswitch.test;

/** Geometry in VietMap window pixels. Never infer a numeric limit from a picture. */
final class SignCrop {
    static final int MODE = 3;
    static final int[] DEFAULTS = {83, 50, 96, 125};
    final int x, y, size;
    private SignCrop(int x, int y, int size) {
        this.x = x;
        this.y = y;
        this.size = size;
    }
    static int upgrade(int oldMode) {
        // Preserve a previous explicit opt-out of screenshots.
        return oldMode == 1 ? 1 : MODE;
    }
    static SignCrop of(int width, int height, int[] settings) {
        if (height < 20 || width < height * 1.55f || width > height * 5f) return null;
        int side = Math.max(1, Math.min(height, Math.round(height * settings[2] / 100f)));
        int left = Math.round(width * settings[0] / 100f - side / 2f);
        int top = Math.round(height * settings[1] / 100f - side / 2f);
        return new SignCrop(Math.max(0, Math.min(width-side, left)),
                Math.max(0, Math.min(height-side, top)), side);
    }
}
