/**
 * ATTRIBUTES (from CPU VBO)
 * a_position:       The (x, y) coordinate of one of the 4 quad vertices.
 * a_strokeParams1:  (startX, startY, startSemiAxisX, endX)
 * a_strokeParams2:  (endY, endSemiAxisX, featherAmount, ellipseXToYRatio)
 * a_strokeParams3:  (startLeftX, startLeftY, endLeftX, endLeftY)
 * a_strokeParams4:  (endRightX, endRightY, startRightX, startRightY)
 *
 * UNIFORMS
 * u_mvp:            The Model-View-Projection matrix.
 *
 * VARYINGS (passed to Fragment Shader)
 * v_fragCoord:      The interpolated world-space (x, y) coordinate of this pixel.
 * v_strokeParams1:  (startX, startY, startSemiAxisX, endX)
 * v_strokeParams2:  (endY, endSemiAxisX, featherAmount, ellipseXToYRatio)
 * v_strokeParams3:  (startLeftX, startLeftY, endLeftX, endLeftY)
 * v_strokeParams4:  (endRightX, endRightY, startRightX, startRightY)
 */
attribute vec2 a_position;
attribute vec4 a_strokeParams1;
attribute vec4 a_strokeParams2;
attribute vec4 a_strokeParams3;
attribute vec4 a_strokeParams4;

uniform mat4 u_mvp;

varying vec2 v_fragCoord;
varying vec4 v_strokeParams1;
varying vec4 v_strokeParams2;
varying vec4 v_strokeParams3;
varying vec4 v_strokeParams4;

void main() {
    // Project the quad vertex onto the screen
    gl_Position = u_mvp * vec4(a_position, 0.0, 1.0);

    // Pass the vertex's original world-space position to the fragment shader.
    // This is the coordinate 'p' that we will test against the SDF.
    v_fragCoord = a_position;

    // Pass all stroke parameters through to the fragment shader
    v_strokeParams1 = a_strokeParams1;
    v_strokeParams2 = a_strokeParams2;
    v_strokeParams3 = a_strokeParams3;
    v_strokeParams4 = a_strokeParams4;
}