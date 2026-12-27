package com.javablocks.core.render;

/**
 * Generates GLSL ES 1.00 / OpenGL 2.1 compatible shader sources for the JavaBlocks forward+ PBR
 * pipeline. Keeping generation in Java makes shader permutations testable without a GL context.
 */
public final class ShaderSourceFactory {
    public record ShaderFeatures(boolean shadows, boolean ibl, boolean fog, boolean normalMap) {
        public static ShaderFeatures forwardDefault() {
            return new ShaderFeatures(true, true, true, false);
        }
    }

    private ShaderSourceFactory() {
    }

    public static String pbrVertex(ShaderFeatures features) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("attribute vec3 a_position;\n");
        sb.append("attribute vec3 a_normal;\n");
        sb.append("attribute vec2 a_texCoord0;\n");
        sb.append("uniform mat4 u_projView;\n");
        sb.append("uniform mat4 u_world;\n");
        sb.append("uniform mat3 u_normalMatrix;\n");
        sb.append("varying vec3 v_worldPos;\n");
        sb.append("varying vec3 v_worldNormal;\n");
        sb.append("varying vec2 v_uv;\n");
        if (features.shadows()) {
            sb.append("uniform mat4 u_shadowMatrix;\n");
            sb.append("varying vec4 v_shadowCoord;\n");
        }
        if (features.normalMap()) {
            sb.append("attribute vec4 a_tangent;\n");
            sb.append("varying mat3 v_tangentToWorld;\n");
        }
        sb.append("void main() {\n");
        sb.append("  vec4 worldPos = u_world * vec4(a_position, 1.0);\n");
        sb.append("  v_worldPos = worldPos.xyz;\n");
        sb.append("  v_worldNormal = normalize(u_normalMatrix * a_normal);\n");
        sb.append("  v_uv = a_texCoord0;\n");
        if (features.normalMap()) {
            sb.append("  vec3 T = normalize(u_normalMatrix * a_tangent.xyz);\n");
            sb.append("  vec3 N = v_worldNormal;\n");
            sb.append("  vec3 B = cross(N, T) * a_tangent.w;\n");
            sb.append("  v_tangentToWorld = mat3(T, B, N);\n");
        }
        if (features.shadows()) {
            sb.append("  v_shadowCoord = u_shadowMatrix * worldPos;\n");
        }
        sb.append("  gl_Position = u_projView * worldPos;\n");
        sb.append("}\n");
        return sb.toString();
    }

    public static String pbrFragment(ShaderFeatures features) {
        StringBuilder sb = new StringBuilder(8192);
        sb.append("#ifdef GL_ES\nprecision highp float;\n#endif\n");
        sb.append("uniform vec3 u_cameraPos;\n");
        sb.append("uniform vec3 u_baseColor;\n");
        sb.append("uniform float u_alpha;\n");
        sb.append("uniform float u_metallic;\n");
        sb.append("uniform float u_roughness;\n");
        sb.append("uniform vec3 u_emissive;\n");
        sb.append("uniform float u_emissiveIntensity;\n");
        sb.append("uniform float u_clearcoat;\n");
        sb.append("uniform float u_clearcoatRoughness;\n");
        sb.append("uniform float u_transmission;\n");
        sb.append("uniform float u_sheen;\n");
        sb.append("uniform float u_iblIntensity;\n");
        sb.append("uniform vec3 u_skyColor;\n");
        sb.append("uniform vec3 u_horizonColor;\n");
        sb.append("uniform vec3 u_groundColor;\n");
        sb.append("uniform vec3 u_ambientColor;\n");
        sb.append("uniform float u_ambientIntensity;\n");
        sb.append("uniform vec3 u_sunDirection;\n");
        sb.append("uniform vec3 u_sunColor;\n");
        sb.append("uniform int u_numPointLights;\n");
        sb.append("uniform vec3 u_pointPositions[8];\n");
        sb.append("uniform vec3 u_pointColors[8];\n");
        sb.append("uniform float u_pointRanges[8];\n");
        sb.append("varying vec3 v_worldPos;\n");
        sb.append("varying vec3 v_worldNormal;\n");
        sb.append("varying vec2 v_uv;\n");
        if (features.normalMap()) {
            sb.append("uniform sampler2D u_normalTexture;\n");
            sb.append("uniform float u_normalStrength;\n");
            sb.append("varying mat3 v_tangentToWorld;\n");
        }
        if (features.shadows()) {
            sb.append("uniform int u_shadowEnabled;\n");
            sb.append("uniform sampler2D u_shadowMap;\n");
            sb.append("uniform float u_shadowTexel;\n");
            sb.append("uniform float u_shadowBias;\n");
            sb.append("varying vec4 v_shadowCoord;\n");
        }
        if (features.fog()) {
            sb.append("uniform int u_fogEnabled;\n");
            sb.append("uniform vec3 u_fogColor;\n");
            sb.append("uniform float u_fogDensity;\n");
        }
        sb.append(PBR_FUNCTIONS);
        if (features.shadows()) sb.append(SHADOW_FUNCTIONS);
        sb.append("void main() {\n");
        sb.append("  vec3 baseColor = u_baseColor;\n");
        sb.append("  vec3 N = normalize(v_worldNormal);\n");
        sb.append("  if (!gl_FrontFacing) N = -N;\n");
        if (features.normalMap()) {
            sb.append("  vec3 mapN = texture2D(u_normalTexture, v_uv).xyz * 2.0 - 1.0;\n");
            sb.append("  mapN.xy *= u_normalStrength;\n");
            sb.append("  N = normalize(v_tangentToWorld * mapN);\n");
        }
        sb.append("  vec3 V = normalize(u_cameraPos - v_worldPos);\n");
        sb.append("  float NdotV = max(dot(N, V), 0.0001);\n");
        sb.append("  float roughness = clamp(u_roughness, 0.045, 1.0);\n");
        sb.append("  float metallic = clamp(u_metallic, 0.0, 1.0);\n");
        sb.append("  vec3 F0 = mix(vec3(0.04), baseColor, metallic);\n");
        sb.append("  vec3 Lo = vec3(0.0);\n");
        sb.append("  // Primary directional sun with GGX specular + Lambert diffuse.\n");
        sb.append("  {\n");
        sb.append("    vec3 L = normalize(-u_sunDirection);\n");
        sb.append("    float NdotL = max(dot(N, L), 0.0);\n");
        sb.append("    if (NdotL > 0.0) {\n");
        sb.append("      vec3 H = normalize(V + L);\n");
        sb.append("      float NdotH = max(dot(N, H), 0.0);\n");
        sb.append("      float HdotV = max(dot(H, V), 0.0);\n");
        sb.append("      float D = distributionGGX(NdotH, roughness);\n");
        sb.append("      float G = geometrySmith(NdotV, NdotL, roughness);\n");
        sb.append("      vec3 F = fresnelSchlick(HdotV, F0);\n");
        sb.append("      vec3 specular = (D * G * F) / max(4.0 * NdotV * NdotL, 0.001);\n");
        sb.append("      specular *= 1.0 + u_clearcoat * clearcoatLobe(NdotH, u_clearcoatRoughness);\n");
        sb.append("      vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);\n");
        sb.append("      float visibility = 1.0;\n");
        if (features.shadows()) sb.append("      visibility = 1.0 - sampleShadow(N, L);\n");
        sb.append("      Lo += (kD * baseColor / PI + specular) * u_sunColor * NdotL * visibility;\n");
        sb.append("    }\n");
        sb.append("  }\n");
        sb.append("  // Local point/spot lights (spot lights are treated as point lights in the fast shader).\n");
        sb.append("  for (int i = 0; i < 8; i++) {\n");
        sb.append("    if (i >= u_numPointLights) break;\n");
        sb.append("    vec3 Lvec = u_pointPositions[i] - v_worldPos;\n");
        sb.append("    float dist = length(Lvec);\n");
        sb.append("    float range = max(u_pointRanges[i], 0.001);\n");
        sb.append("    float window = clamp(1.0 - dist / range, 0.0, 1.0);\n");
        sb.append("    float attenuation = (window * window) / (dist * dist + 1.0);\n");
        sb.append("    vec3 L = Lvec / max(dist, 0.0001);\n");
        sb.append("    float NdotL = max(dot(N, L), 0.0);\n");
        sb.append("    if (NdotL > 0.0 && attenuation > 0.0) {\n");
        sb.append("      vec3 H = normalize(V + L);\n");
        sb.append("      float NdotH = max(dot(N, H), 0.0);\n");
        sb.append("      float D = distributionGGX(NdotH, roughness);\n");
        sb.append("      float G = geometrySmith(NdotV, NdotL, roughness);\n");
        sb.append("      vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);\n");
        sb.append("      vec3 specular = (D * G * F) / max(4.0 * NdotV * NdotL, 0.001);\n");
        sb.append("      vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);\n");
        sb.append("      Lo += (kD * baseColor / PI + specular) * u_pointColors[i] * attenuation * NdotL;\n");
        sb.append("    }\n");
        sb.append("  }\n");
        sb.append("  vec3 color = Lo + emissive(baseColor, u_emissive, u_emissiveIntensity);\n");
        if (features.ibl()) {
            sb.append("  vec3 R = reflect(-V, N);\n");
            sb.append("  float hemi = clamp(R.y * 0.5 + 0.5, 0.0, 1.0);\n");
            sb.append("  vec3 envColor = mix(u_groundColor, mix(u_horizonColor, u_skyColor, smoothstep(0.1, 0.9, R.y)), smoothstep(-0.25, 0.35, R.y));\n");
            sb.append("  vec3 Fenv = fresnelSchlick(NdotV, F0);\n");
            sb.append("  vec3 diffuseEnv = mix(u_groundColor, u_skyColor, N.y * 0.5 + 0.5) * baseColor * (1.0 - metallic) * u_ambientIntensity * u_ambientColor;\n");
            sb.append("  vec3 specEnv = envColor * Fenv * (1.0 - roughness * 0.72) * u_iblIntensity;\n");
            sb.append("  vec3 sheenColor = baseColor * u_sheen * pow(1.0 - NdotV, 3.0) * envColor;\n");
            sb.append("  vec3 transmitted = envColor * baseColor * u_transmission * 0.65;\n");
            sb.append("  color += diffuseEnv + specEnv + sheenColor + transmitted;\n");
        }
        if (features.fog()) {
            sb.append("  if (u_fogEnabled == 1) {\n");
            sb.append("    float fogDist = length(u_cameraPos - v_worldPos);\n");
            sb.append("    float fogFactor = 1.0 - exp(-u_fogDensity * u_fogDensity * fogDist * fogDist);\n");
            sb.append("    color = mix(color, u_fogColor, clamp(fogFactor, 0.0, 0.85));\n");
            sb.append("  }\n");
        }
        sb.append("  gl_FragColor = vec4(color, u_alpha);\n");
        sb.append("}\n");
        return sb.toString();
    }

    public static String shadowVertex() {
        return """
                attribute vec3 a_position;
                uniform mat4 u_lightProjView;
                uniform mat4 u_world;
                void main() {
                  gl_Position = u_lightProjView * u_world * vec4(a_position, 1.0);
                }
                """;
    }

    public static String shadowFragment() {
        return SHADOW_PACK_FUNCTIONS + """
                void main() {
                  gl_FragColor = packDepth(gl_FragCoord.z);
                }
                """;
    }

    public static String fullscreenVertex() {
        return """
                attribute vec3 a_position;
                attribute vec2 a_texCoord0;
                varying vec2 v_uv;
                varying vec2 v_ndc;
                void main() {
                  v_uv = a_texCoord0;
                  v_ndc = a_position.xy;
                  gl_Position = vec4(a_position.xy, 0.0, 1.0);
                }
                """;
    }

    public static String skyFragment() {
        return """
                #ifdef GL_ES
                precision highp float;
                #endif
                uniform mat4 u_invViewProj;
                uniform vec3 u_cameraPos;
                uniform vec3 u_skyColor;
                uniform vec3 u_horizonColor;
                uniform vec3 u_groundColor;
                uniform vec3 u_sunDirection;
                uniform vec3 u_sunColor;
                varying vec2 v_ndc;
                void main() {
                  vec4 farPoint = u_invViewProj * vec4(v_ndc, 1.0, 1.0);
                  vec3 dir = normalize(farPoint.xyz / farPoint.w - u_cameraPos);
                  float h = clamp(dir.y, -1.0, 1.0);
                  vec3 color = mix(u_horizonColor, u_skyColor, pow(max(h, 0.0), 0.55));
                  color = mix(color, u_groundColor, smoothstep(0.02, -0.22, h));
                  float sunDot = max(dot(dir, normalize(-u_sunDirection)), 0.0);
                  color += u_sunColor * pow(sunDot, 256.0) * 0.6;
                  color += u_sunColor * pow(sunDot, 8.0) * 0.06;
                  gl_FragColor = vec4(color, 1.0);
                }
                """;
    }

    public static String brightPassFragment() {
        return """
                #ifdef GL_ES
                precision highp float;
                #endif
                uniform sampler2D u_scene;
                uniform float u_threshold;
                uniform float u_knee;
                varying vec2 v_uv;
                void main() {
                  vec3 color = texture2D(u_scene, v_uv).rgb;
                  float brightness = max(color.r, max(color.g, color.b));
                  float soft = clamp(brightness - u_threshold + u_knee, 0.0, 2.0 * u_knee);
                  soft = soft * soft / (4.0 * u_knee + 0.0001);
                  float contribution = max(soft, brightness - u_threshold) / max(brightness, 0.0001);
                  gl_FragColor = vec4(color * contribution, 1.0);
                }
                """;
    }

    public static String blurFragment() {
        return """
                #ifdef GL_ES
                precision highp float;
                #endif
                uniform sampler2D u_texture;
                uniform vec2 u_direction;
                varying vec2 v_uv;
                void main() {
                  vec3 c = texture2D(u_texture, v_uv).rgb * 0.227027;
                  c += texture2D(u_texture, v_uv + u_direction * 1.384615).rgb * 0.316216;
                  c += texture2D(u_texture, v_uv - u_direction * 1.384615).rgb * 0.316216;
                  c += texture2D(u_texture, v_uv + u_direction * 3.230769).rgb * 0.070270;
                  c += texture2D(u_texture, v_uv - u_direction * 3.230769).rgb * 0.070270;
                  gl_FragColor = vec4(c, 1.0);
                }
                """;
    }

    public static String compositeFragment() {
        return """
                #ifdef GL_ES
                precision highp float;
                #endif
                uniform sampler2D u_scene;
                uniform sampler2D u_bloom;
                uniform int u_bloomEnabled;
                uniform int u_fxaaEnabled;
                uniform float u_bloomIntensity;
                uniform float u_exposure;
                uniform float u_vignette;
                uniform vec2 u_texel;
                varying vec2 v_uv;

                vec3 acesToneMap(vec3 x) {
                  const float a = 2.51;
                  const float b = 0.03;
                  const float c = 2.43;
                  const float d = 0.59;
                  const float e = 0.14;
                  return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
                }

                vec3 sampleCombined(vec2 uv) {
                  vec3 color = texture2D(u_scene, uv).rgb;
                  if (u_bloomEnabled == 1) color += texture2D(u_bloom, uv).rgb * u_bloomIntensity;
                  return color;
                }

                float luminance(vec3 c) {
                  return dot(c, vec3(0.299, 0.587, 0.114));
                }

                vec3 fxaa(vec2 uv, vec3 center) {
                  vec3 luma = vec3(0.299, 0.587, 0.114);
                  float lumaM = dot(center, luma);
                  float lumaN = dot(sampleCombined(uv + vec2(0.0, u_texel.y)), luma);
                  float lumaS = dot(sampleCombined(uv - vec2(0.0, u_texel.y)), luma);
                  float lumaE = dot(sampleCombined(uv + vec2(u_texel.x, 0.0)), luma);
                  float lumaW = dot(sampleCombined(uv - vec2(u_texel.x, 0.0)), luma);
                  float lumaNW = dot(sampleCombined(uv + vec2(-u_texel.x, u_texel.y)), luma);
                  float lumaNE = dot(sampleCombined(uv + vec2(u_texel.x, u_texel.y)), luma);
                  float lumaSW = dot(sampleCombined(uv + vec2(-u_texel.x, -u_texel.y)), luma);
                  float lumaSE = dot(sampleCombined(uv + vec2(u_texel.x, -u_texel.y)), luma);
                  float lumaMin = min(lumaM, min(min(lumaN, lumaS), min(lumaE, lumaW)));
                  float lumaMax = max(lumaM, max(max(lumaN, lumaS), max(lumaE, lumaW)));
                  if (lumaMax - lumaMin < max(0.0312, lumaMax * 0.125)) return center;
                  vec2 dir = vec2(-((lumaNW + lumaNE) - (lumaSW + lumaSE)), ((lumaNW + lumaSW) - (lumaNE + lumaSE)));
                  float dirReduce = max((lumaNW + lumaNE + lumaSW + lumaSE) * 0.03125, 0.0078125);
                  float rcpDirMin = 1.0 / (min(abs(dir.x), abs(dir.y)) + dirReduce);
                  dir = clamp(dir * rcpDirMin, vec2(-8.0), vec2(8.0)) * u_texel;
                  vec3 rgbA = 0.5 * (sampleCombined(uv + dir * (1.0 / 3.0 - 0.5)) + sampleCombined(uv + dir * (2.0 / 3.0 - 0.5)));
                  vec3 rgbB = rgbA * 0.5 + 0.25 * (sampleCombined(uv + dir * -0.5) + sampleCombined(uv + dir * 0.5));
                  float lumaB = luminance(rgbB);
                  return (lumaB < lumaMin || lumaB > lumaMax) ? rgbA : rgbB;
                }

                void main() {
                  vec3 color = sampleCombined(v_uv);
                  if (u_fxaaEnabled == 1) color = fxaa(v_uv, color);
                  color = acesToneMap(color * u_exposure);
                  color = pow(clamp(color, 0.0, 1.0), vec3(1.0 / 2.2));
                  vec2 q = v_uv - 0.5;
                  float vignette = clamp(1.0 - dot(q, q) * u_vignette * 2.2, 0.0, 1.0);
                  color *= vignette;
                  gl_FragColor = vec4(color, 1.0);
                }
                """;
    }

    private static final String PBR_FUNCTIONS = """
            const float PI = 3.14159265359;
            vec3 fresnelSchlick(float cosTheta, vec3 F0) {
              return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
            }
            float distributionGGX(float NdotH, float roughness) {
              float a = roughness * roughness;
              float a2 = a * a;
              float denom = NdotH * NdotH * (a2 - 1.0) + 1.0;
              return a2 / max(PI * denom * denom, 0.0001);
            }
            float geometrySchlickGGX(float NdotX, float roughness) {
              float r = roughness + 1.0;
              float k = (r * r) / 8.0;
              return NdotX / max(NdotX * (1.0 - k) + k, 0.0001);
            }
            float geometrySmith(float NdotV, float NdotL, float roughness) {
              return geometrySchlickGGX(NdotV, roughness) * geometrySchlickGGX(NdotL, roughness);
            }
            float clearcoatLobe(float NdotH, float roughness) {
              float a = max(roughness * roughness, 0.002);
              float d = NdotH * NdotH * (a * a - 1.0) + 1.0;
              return (a * a) / max(PI * d * d, 0.0001);
            }
            vec3 emissive(vec3 baseColor, vec3 emissiveColor, float intensity) {
              return emissiveColor * intensity;
            }
            """;

    private static final String SHADOW_PACK_FUNCTIONS = """
            #ifdef GL_ES
            precision highp float;
            #endif
            vec4 packDepth(float depth) {
              const vec4 bitShift = vec4(256.0 * 256.0 * 256.0, 256.0 * 256.0, 256.0, 1.0);
              const vec4 bitMask = vec4(0.0, 1.0 / 256.0, 1.0 / 256.0, 1.0 / 256.0);
              vec4 res = fract(depth * bitShift);
              res -= res.xxyz * bitMask;
              return res;
            }
            """;

    private static final String SHADOW_FUNCTIONS = """
            float unpackDepth(vec4 rgba) {
              return dot(rgba, vec4(1.0 / (256.0 * 256.0 * 256.0), 1.0 / (256.0 * 256.0), 1.0 / 256.0, 1.0));
            }
            float sampleShadow(vec3 N, vec3 L) {
              if (u_shadowEnabled == 0) return 0.0;
              if (v_shadowCoord.w <= 0.0) return 0.0;
              vec3 proj = v_shadowCoord.xyz / v_shadowCoord.w;
              if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0 || proj.z > 1.0) return 0.0;
              float bias = max(u_shadowBias * (1.0 - dot(N, L)), u_shadowBias * 0.25);
              float shadow = 0.0;
              for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                  vec2 offset = vec2(float(x), float(y)) * u_shadowTexel;
                  float stored = unpackDepth(texture2D(u_shadowMap, proj.xy + offset));
                  shadow += (proj.z - bias > stored) ? 1.0 : 0.0;
                }
              }
              return shadow / 9.0;
            }
            """;
}
