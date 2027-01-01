package com.bestgearsetup.data;

import lombok.RequiredArgsConstructor;

/**
 * Temporary boss states selected separately from the bundled monster variants.
 * A phase only changes the target it names; other targets ignore it.
 */
@RequiredArgsConstructor
public enum Phase {

STANDARD("Standard"),
HUEYCOATL_PILLAR("Hueycoatl pillar"),
ROYAL_TITANS_OUT_OF_MELEE("Titans out of melee"),
ABYSSAL_SIRE_TRANSITION("Sire transition"),
MOKHAIOTL_SHIELDED("Mokhaiotl shielded"),
MOKHAIOTL_BURROWING("Mokhaiotl burrowing"),
TD_UNSHIELDED("Tormented Demon unshielded"),
TD_DEFENCELESS("TD shield, defenceless"), YAMA_MELEE_TANK("Partner tanks with Melee"),
BORK_75("Smorks at 75%"), BORK_50("Smorks at 50%"), BORK_25("Smorks at 25%"),
BORK_STUNNED("Bork cannon stun");

private final String label;

@Override public String toString(){return label;}
}
