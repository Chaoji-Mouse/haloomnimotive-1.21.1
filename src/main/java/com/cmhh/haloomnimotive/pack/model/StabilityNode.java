package com.cmhh.haloomnimotive.pack.model;

// One node of an electronic-stability curve ("electronic stability", see docs/attachmentsdatasample.md):
// at a drift slide angle (degrees between the velocity direction and the heading), the with-turn
// steering sensitivity multiplier. Linear between nodes; the FIRST node must be sensitivity 1 (no
// damping at small angles). Lower sensitivity = the with-turn steering (正打) is damped harder as the
// drift slides further out. Counter-steering (反打) is never affected.
public record StabilityNode(double angle, double sensitivity) {
}
