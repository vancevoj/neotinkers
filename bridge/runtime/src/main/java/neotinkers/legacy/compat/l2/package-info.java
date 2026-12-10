/**
 * L2 Library 2 (1.20.1) pieces that L2 Library 3 (1.21.1) rebuilt in an incompatible way, for 1.20.1 addons that use it
 * (Tinkers Golem): packets as classes with serial fields (L2 3 wants records), entity capabilities (attachments now) and the
 * damage tracker's attack cache (split into damage data views). The classes only touch L2 when an addon calls them.
 */
package neotinkers.legacy.compat.l2;
