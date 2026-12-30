package dev.hyperspacewormholes.hyperspace;

// The normal (nx, nz) points away from the island. along is how far down the line it is and phase is for the creeping
record EdgePoint(float x, float y, float z, float nx, float nz, float along, float phase) {
    EdgePoint(float x, float y, float z) {
        this(x, y, z, 0, 0, 0, 0);
    }

    float getDistance(EdgePoint other) {
        return (float) Math.hypot(other.x - x, other.z - z);
    }

    EdgePoint getMidpoint(EdgePoint other, float along, float y) {
        float middleX = nx + other.nx, middleZ = nz + other.nz;
        float length = (float) Math.hypot(middleX, middleZ);
        float turn = other.phase - phase; // atan2 jumps once per lap and it's always by whole turns
        return new EdgePoint((x + other.x) / 2, y, (z + other.z) / 2,
                length == 0 ? nx : middleX / length,
                length == 0 ? nz : middleZ / length,
                (this.along + along) / 2, phase + (turn - Math.round(turn)) / 2);
    }
}
