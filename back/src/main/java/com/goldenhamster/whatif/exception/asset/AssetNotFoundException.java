package com.goldenhamster.whatif.exception.asset;

import com.goldenhamster.whatif.exception.NotFoundException;

public class AssetNotFoundException extends NotFoundException {

    public AssetNotFoundException() {
        super("자산을 찾을 수 없습니다.");
    }
}
