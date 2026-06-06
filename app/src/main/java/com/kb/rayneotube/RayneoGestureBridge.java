package com.kb.rayneotube;

final class RayneoGestureBridge {
    interface Receiver {
        void onTempleClick();
        void onTempleDoubleClick();
        void onTempleSlideForward();
        void onTempleSlideBackward();
    }

    private RayneoGestureBridge() {
    }

    static void click(Receiver receiver) {
        receiver.onTempleClick();
    }

    static void doubleClick(Receiver receiver) {
        receiver.onTempleDoubleClick();
    }

    static void slideForward(Receiver receiver) {
        receiver.onTempleSlideForward();
    }

    static void slideBackward(Receiver receiver) {
        receiver.onTempleSlideBackward();
    }
}
