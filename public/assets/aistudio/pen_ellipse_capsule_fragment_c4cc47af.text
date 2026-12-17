precision highp float;

// Uniforms
uniform vec4 u_color;// The base color of the stroke

// Varyings (interpolated from Vertex Shader)
varying vec2 v_fragCoord;// The world-space coordinate (x, y) of this pixel
varying vec4 v_strokeParams1;// (startX, startY, startSemiAxisX, endX)
varying vec4 v_strokeParams2;// (endY, endSemiAxisX, featherAmount, ellipseXToYRatio)
varying vec4 v_strokeParams3;// (startLeft.x, startLeft.y, endLeft.x, endLeft.y)
varying vec4 v_strokeParams4;// (endRight.x, endRight.y, startRight.x, startRight.y)

const float EPS = 1e-6;

/**
 * Calculates an approximate Signed Distance Field (SDF) for an
 * axis-aligned ellipse centered at the origin.
 *
 * This uses the ellipse's implicit function and gradient to approximate
 * the signed distance efficiently.
 *
 * @param p   The point relative to the ellipse center.
 * @param rx  The ellipse semi-axis on X.
 * @param ry  The ellipse semi-axis on Y.
 * @return    The signed distance (negative inside, positive outside).
 */
float sdAxisAlignedEllipse(vec2 p, float rx, float ry) {
    // --- 1. Normalize by ellipse axes ---
    vec2 axes = vec2(rx, ry);
    vec2 invAxes = 1.0 / axes;
    vec2 invAxes2 = invAxes * invAxes;

    // Implicit ellipse value: < 0 inside, = 0 on boundary, > 0 outside
    float f = dot(p * invAxes, p * invAxes) - 1.0;

    // --- 2. Gradient-based distance approximation ---
    vec2 grad = 2.0 * p * invAxes2;
    float gradLen = length(grad);

    // Avoid division by zero near the center
    if (gradLen < EPS) {
        return -min(rx, ry);
    }

    return f / gradLen;
}

float cross2d(vec2 a, vec2 b) {
    return a.x * b.y - a.y * b.x;
}

float sdSegment(vec2 p, vec2 a, vec2 b) {
    // Vector from segment start to point
    vec2 pa = p - a;
    // Segment direction
    vec2 ba = b - a;

    float lenSq = dot(ba, ba);
    if (lenSq < EPS * EPS) {
        return length(pa);
    }

    // Project point onto the segment and clamp to [0, 1]
    float h = clamp(dot(pa, ba) / lenSq, 0.0, 1.0);
    return length(pa - ba * h);
}

/**
 * Calculates the Signed Distance Field (SDF) for a convex quadrilateral.
 *
 * The distance is the minimum distance to the 4 edges, and the sign is
 * determined by checking whether the point lies consistently on the same
 * side of all edges.
 *
 * @param p  The current pixel's coordinate.
 * @param a  Quad vertex A.
 * @param b  Quad vertex B.
 * @param c  Quad vertex C.
 * @param d  Quad vertex D.
 * @return   The signed distance (negative inside, positive outside).
 */
float sdConvexQuad(vec2 p, vec2 a, vec2 b, vec2 c, vec2 d) {
    // --- 1. Distance to the closest edge ---
    float dist = min(
    min(sdSegment(p, a, b), sdSegment(p, b, c)),
    min(sdSegment(p, c, d), sdSegment(p, d, a))
    );

    // --- 2. Inside / Outside test ---
    float s0 = cross2d(b - a, p - a);
    float s1 = cross2d(c - b, p - b);
    float s2 = cross2d(d - c, p - c);
    float s3 = cross2d(a - d, p - d);

    float minS = min(min(s0, s1), min(s2, s3));
    float maxS = max(max(s0, s1), max(s2, s3));

    // Inside if all edge tests have the same sign
    return (minS >= 0.0 || maxS <= 0.0) ? -dist : dist;
}

/**
 * Calculates the Signed Distance Field (SDF) for an "ellipse capsule"
 * made of two ellipses and a tangent-connected middle quad.
 *
 * It also handles the degenerate case where the two ellipse centers
 * overlap by falling back to the larger ellipse.
 *
 * @param p                 The current pixel's coordinate.
 * @param pa                The center of the start ellipse.
 * @param pb                The center of the end ellipse.
 * @param startSemiAxisX    The start ellipse semi-axis on X.
 * @param endSemiAxisX      The end ellipse semi-axis on X.
 * @param ellipseXToYRatio  The X:Y axis ratio of the ellipses.
 * @param startLeft         The left tangent point on the start ellipse.
 * @param endLeft           The left tangent point on the end ellipse.
 * @param endRight          The right tangent point on the end ellipse.
 * @param startRight        The right tangent point on the start ellipse.
 * @return                  The signed distance (negative inside, positive outside).
 */
float sdEllipseCapsule(
vec2 p,
vec2 pa,
vec2 pb,
float startSemiAxisX,
float endSemiAxisX,
float ellipseXToYRatio,
vec2 startLeft,
vec2 endLeft,
vec2 endRight,
vec2 startRight
) {
    // --- 1. Derive Y semi-axes from the shared axis ratio ---
    float startSemiAxisY = startSemiAxisX / ellipseXToYRatio;
    float endSemiAxisY = endSemiAxisX / ellipseXToYRatio;

    vec2 ba = pb - pa;

    // --- 2. FALLBACK for overlapping centers ---
    if (dot(ba, ba) < EPS * EPS) {
        if (startSemiAxisX >= endSemiAxisX) {
            return sdAxisAlignedEllipse(p - pa, startSemiAxisX, startSemiAxisY);
        } else {
            return sdAxisAlignedEllipse(p - pb, endSemiAxisX, endSemiAxisY);
        }
    }

    // --- 3. Distances to the 3 union parts ---
    float startDist = sdAxisAlignedEllipse(p - pa, startSemiAxisX, startSemiAxisY);
    float endDist = sdAxisAlignedEllipse(p - pb, endSemiAxisX, endSemiAxisY);
    float bodyDist = sdConvexQuad(p, startLeft, endLeft, endRight, startRight);

    // --- 4. Union of start ellipse, end ellipse, and middle quad ---
    return min(min(startDist, endDist), bodyDist);
}

void main() {
    // --- 1. Unpack parameters from varyings ---
    vec2 startPos = v_strokeParams1.xy;
    float startSemiAxisX = v_strokeParams1.z;
    vec2 endPos = vec2(v_strokeParams1.w, v_strokeParams2.x);
    float endSemiAxisX = v_strokeParams2.y;
    float feather = v_strokeParams2.z;
    float ellipseXToYRatio = v_strokeParams2.w;

    vec2 startLeft = v_strokeParams3.xy;
    vec2 endLeft = v_strokeParams3.zw;
    vec2 endRight = v_strokeParams4.xy;
    vec2 startRight = v_strokeParams4.zw;

    // --- 2. Calculate Signed Distance ---
    float dist = sdEllipseCapsule(
    v_fragCoord,
    startPos,
    endPos,
    startSemiAxisX,
    endSemiAxisX,
    ellipseXToYRatio,
    startLeft,
    endLeft,
    endRight,
    startRight
    );

    // --- 3. Calculate Alpha ---
    float alpha = smoothstep(feather, -feather, dist);

    // --- 4. Output Premultiplied Alpha Color ---
    float finalAlpha = u_color.a * alpha;
    gl_FragColor = vec4(u_color.rgb * finalAlpha, finalAlpha);
}