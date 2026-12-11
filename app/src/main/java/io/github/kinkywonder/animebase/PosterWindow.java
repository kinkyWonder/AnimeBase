package io.github.kinkywonder.animebase;

/** Vertical viewport overlap, with a small buffer on both sides for scrolling. */
final class PosterWindow {
    private PosterWindow(){}
    static boolean contains(int top,int height,int viewport,int margin){
        return height>0&&viewport>0&&top<(long)viewport+margin&&(long)top+height>-(long)margin;
    }
}
