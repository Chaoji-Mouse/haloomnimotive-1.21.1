package com.cmhh.haloomnimotive.pack.model;

// A part's REQUIRED counterpart (the optional `requirement` object of a part file), and the `condition`
// string that satisfies it. Together they express "this part only works alongside a part that is like
// this" - e.g. an electric motor that only accepts a transmission built for it.
//
//   requirement { "attachment tag": <槽位标签>, "attachment condition": <条件字符串> }
//   condition   <条件字符串>
//
// The rule is MUTUAL, not one-way: a requirement only matches a condition and vice versa, so a part
// with no requirement never pairs with a part that declares a condition, and a part with a requirement
// never pairs with a part that declares none. See PackManager.requirementSatisfied.
//
// `tag` is the chassis attachment TAG the requirement points at (e.g. "transmission"), so a part can
// require something in a specific slot rather than "anywhere in the vehicle".
public record PartRequirement(String tag, String condition) {
}
