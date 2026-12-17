precision highp float;

// Uniforms
uniform vec4 u_color; // The base color of the stroke

// Varyings (interpolated from Vertex Shader)
varying vec2 v_fragCoord;     // The world-space coordinate (x, y) of this pixel
varying vec4 v_strokeParams1; // (startX, startY, startRadius, endX)
varying vec4 v_strokeParams2; // (endY, endRadius, featherAmount, unused)

/**
 * Calculates the Signed Distance Field (SDF) for an "uneven capsule"
 * (two circles of different radii, connected by their common tangents).
 * This provides a mathematically precise "straight edge" connection.
 *
 * It also handles the "overlapping circles" case by falling back
 * to rendering only the larger of the two circles.
 *
 * @param p   The current pixel's coordinate.
 * @param pa  The center of the start circle.
 * @param pb  The center of the end circle.
 * @param ra  The radius of the start circle.
 * @param rb  The radius of the end circle.
 * @return    The signed distance (negative inside, positive outside).
 */
float sdUnevenCapsule(vec2 p, vec2 pa, vec2 pb, float ra, float rb) {

  // --- 1. Coordinate System Setup ---
  // Vector from start center to pixel
  vec2 p_rel = p - pa;
  // Vector from start center to end center (the "spine")
  vec2 ba = pb - pa;

  // Spine length squared (dot(ba, ba))
  float h = dot(ba, ba);
  // Radius difference
  float b = ra - rb;

  // --- 2. FALLBACK for Overlapping Circles ---
  // Check if (radius_diff)^2 >= (distance_between_centers)^2
  // If true, one circle contains the other.
  if (b*b >= h) {
    // Fallback: Just render the *larger* of the two circles.
    // (b > 0) means (ra > rb), so circle A is larger.
    if (b > 0.0) {
      // Return SDF for circle A
      return length(p_rel) - ra;
    } else {
      // rb is larger (or equal). Return SDF for circle B.
      // (p - pb) = (p - pa) - (pb - pa) = p_rel - ba
      return length(p_rel - ba) - rb;
    }
  }

  // --- 3. Normal (Non-Overlapping) Case: Tangent Calculation ---
  // Project p onto the spine's coordinate system
  // q.x = distance perpendicular to spine
  // q.y = distance along spine (projected length)
  // We divide by 'h' (length^2) to normalize the projection
  vec2 q = vec2(dot(p_rel, vec2(ba.y, -ba.x)), dot(p_rel, ba)) / h;

  // We only care about one side (absolute distance)
  q.x = abs(q.x);

  // Calculate tangent point geometry using pre-normalized values
  // c.x = length of the tangent segment (along the spine)
  // c.y = radius difference
  vec2 c = vec2(sqrt(h - b*b), b);

  // --- 4. Region Checks ---
  // Determine which region the pixel 'p' is in:
  // (Start cap, End cap, or Middle tangent)
  float k = c.x * q.y - c.y * q.x;
  float m = dot(c, q);

  // Region 1: Start Circle's influence
  if (k < 0.0) {
    // SDF from p to circle A center
    return length(p_rel) - ra;
  }
  // Region 2: End Circle's influence
  else if (k > c.x) {
    // SDF from p to circle B center
    return length(p_rel - ba) - rb;
  }
  // Region 3: Straight Tangent's influence
  else {
    // Perpendicular distance to the tangent line
    return m - ra;
  }
}

void main() {
  // --- 1. Unpack parameters from varyings ---
  vec2 startPos = v_strokeParams1.xy;
  float startRadius = v_strokeParams1.z;
  vec2 endPos = vec2(v_strokeParams1.w, v_strokeParams2.x);
  float endRadius = v_strokeParams2.y;

  // Get the dynamic feathering amount (passed in from Java)
  float feather = v_strokeParams2.z;

  // --- 2. Calculate Signed Distance ---
  float dist = sdUnevenCapsule(v_fragCoord, startPos, endPos, startRadius, endRadius);

  // --- 3. Calculate Alpha ---
  // Use smoothstep for a branchless, efficient anti-aliasing transition.
  // This maps the 'dist' from [+feather, -feather] to an alpha of [0.0, 1.0]
  //
  // When dist = feather (outside edge),  alpha = 0.0 (transparent)
  // When dist = -feather (inside edge), alpha = 1.0 (opaque)
  float alpha = smoothstep(feather, -feather, dist);

  // --- 4. Output Premultiplied Alpha Color ---
  // Premultiplication is good for blending
  float finalAlpha = u_color.a * alpha;
  gl_FragColor = vec4(u_color.rgb * finalAlpha, finalAlpha);
}
