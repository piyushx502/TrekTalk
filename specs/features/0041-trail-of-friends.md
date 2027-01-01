# Spec: The trail of friends

**Status:** approved by the owner on 2027-01-01 with the [drawings](https://claude.ai/artifact/KfkWwKr8dgCyBcSpfJYLoJ), then made smaller on request. The test with two phones is open.

## What the user sees

1. A tap on a friend on the map opens their card and shows the whole way they have walked since they joined the squad trek. More friends can show at once.
2. A second tap hides the trail, and closes their card if it is open. Closing a card leaves the trail.
3. Each friend has a colour, never red. Their circle has it too while the trail shows.
4. Where something is missing, dots join both ends until the phone of that friend has sent the real way.

## The rules

1. Nothing from before the friend joined or after they finished is sent, also if a clock is wrong.
2. The whole squad can see trails, also people at home. The sheet before joining and Privacy say so.
3. Trails are only in memory. They go when the squad trek is over or TrekTalk is closed, and the phone of the friend sends them again. The server keeps nothing and needs no change.
4. A trail waits behind an SOS, and none shows by itself.

## When things go wrong

A friend with an older version, or one who is offline or has finished, cannot send what is missing: only what this phone heard shows. It asks again every 2 minutes.

## How we will test it

Simulated phones on the PC. Then the owner with two phones, both with the new version: walk apart and tap each other; a few minutes in flight mode, and the real way replaces the dots; finish on both, and no trail is left.
