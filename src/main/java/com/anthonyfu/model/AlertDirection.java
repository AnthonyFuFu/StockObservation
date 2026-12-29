package com.anthonyfu.model;

import java.math.BigDecimal;

/** 到價提醒的方向 */
public enum AlertDirection {

    /** 漲到指定價格以上 */
    ABOVE {
        @Override
        public boolean isReached(BigDecimal close, BigDecimal target) {
            return close.compareTo(target) >= 0;
        }
    },

    /** 跌到指定價格以下 */
    BELOW {
        @Override
        public boolean isReached(BigDecimal close, BigDecimal target) {
            return close.compareTo(target) <= 0;
        }
    };

    public abstract boolean isReached(BigDecimal close, BigDecimal target);
}
