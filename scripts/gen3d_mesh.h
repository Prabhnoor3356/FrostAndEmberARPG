#ifndef GEN3D_MESH_H
#define GEN3D_MESH_H

#include "gen3d_common.h"

#define F3D_MAX_VERTS 22000
#define F3D_MAX_INDICES 65000

typedef struct {
    char id[64];
    char diffuse[128];
    char specular[128];
    char emissive[128];
    float kd[4], ks[4], ke[4];
    float shininess;
} F3dMat;

typedef struct {
    char id[64];
    int mat_idx;
    float *verts; // 12 floats per vertex: px,py,pz, nx,ny,nz, u,v, r,g,b,a
    int vert_count;
    int vert_cap;
    uint16_t *indices;
    int index_count;
    int index_cap;
} F3dMesh;

typedef struct {
    char id[64];
    int parent_idx;
    float tx, ty, tz;
    float qx, qy, qz, qw;
    float sx, sy, sz;
    int mesh_idx;
} F3dNode;

typedef struct {
    F3dMat mats[16];
    int mat_count;
    F3dMesh meshes[32];
    int mesh_count;
    F3dNode nodes[32];
    int node_count;
} F3dModel;

static void f3d_init(F3dModel *m) {
    memset(m, 0, sizeof(*m));
}

static void f3d_free(F3dModel *m) {
    for (int i = 0; i < m->mesh_count; i++) {
        free(m->meshes[i].verts);
        free(m->meshes[i].indices);
    }
    memset(m, 0, sizeof(*m));
}

static int f3d_add_mat(
    F3dModel *m, const char *id,
    const char *kd_tex, const char *ks_tex, const char *ke_tex,
    RGB kd, RGB ks, RGB ke, float shininess
) {
    int idx = m->mat_count++;
    F3dMat *mt = &m->mats[idx];
    snprintf(mt->id, sizeof(mt->id), "%s", id);
    snprintf(mt->diffuse, sizeof(mt->diffuse), "%s", kd_tex ? kd_tex : "");
    snprintf(mt->specular, sizeof(mt->specular), "%s", ks_tex ? ks_tex : "");
    snprintf(mt->emissive, sizeof(mt->emissive), "%s", ke_tex ? ke_tex : "");
    mt->kd[0] = kd.r; mt->kd[1] = kd.g; mt->kd[2] = kd.b; mt->kd[3] = 1.0f;
    mt->ks[0] = ks.r; mt->ks[1] = ks.g; mt->ks[2] = ks.b; mt->ks[3] = 1.0f;
    mt->ke[0] = ke.r; mt->ke[1] = ke.g; mt->ke[2] = ke.b; mt->ke[3] = 1.0f;
    mt->shininess = shininess;
    return idx;
}

static int f3d_add_mesh(F3dModel *m, const char *id, int mat_idx) {
    int idx = m->mesh_count++;
    F3dMesh *ms = &m->meshes[idx];
    snprintf(ms->id, sizeof(ms->id), "%s", id);
    ms->mat_idx = mat_idx;
    ms->vert_cap = 1024;
    ms->verts = (float *)malloc((size_t)ms->vert_cap * 12 * sizeof(float));
    ms->vert_count = 0;
    ms->index_cap = 3072;
    ms->indices = (uint16_t *)malloc((size_t)ms->index_cap * sizeof(uint16_t));
    ms->index_count = 0;
    return idx;
}

static int f3d_add_node(
    F3dModel *m, const char *id, int parent_idx,
    float tx, float ty, float tz, int mesh_idx
) {
    int idx = m->node_count++;
    F3dNode *nd = &m->nodes[idx];
    snprintf(nd->id, sizeof(nd->id), "%s", id);
    nd->parent_idx = parent_idx;
    nd->tx = tx; nd->ty = ty; nd->tz = tz;
    nd->qx = 0.0f; nd->qy = 0.0f; nd->qz = 0.0f; nd->qw = 1.0f;
    nd->sx = 1.0f; nd->sy = 1.0f; nd->sz = 1.0f;
    nd->mesh_idx = mesh_idx;
    return idx;
}

static int mesh_push_v(
    F3dMesh *ms, Vec3 p, Vec3 n, float u, float v, float r, float g, float b
) {
    if (ms->vert_count >= F3D_MAX_VERTS) return ms->vert_count - 1;
    if (ms->vert_count >= ms->vert_cap) {
        ms->vert_cap *= 2;
        if (ms->vert_cap > F3D_MAX_VERTS) ms->vert_cap = F3D_MAX_VERTS;
        ms->verts = (float *)realloc(ms->verts, (size_t)ms->vert_cap * 12 * sizeof(float));
    }
    int idx = ms->vert_count++;
    float *vp = ms->verts + idx * 12;
    Vec3 nn = v3_norm(n);
    vp[0] = p.x; vp[1] = p.y; vp[2] = p.z;
    vp[3] = nn.x; vp[4] = nn.y; vp[5] = nn.z;
    vp[6] = u; vp[7] = v;
    vp[8] = clampf(r, 0.05f, 1.0f);
    vp[9] = clampf(g, 0.05f, 1.0f);
    vp[10] = clampf(b, 0.05f, 1.0f);
    vp[11] = 1.0f;
    return idx;
}

static void mesh_push_tri(F3dMesh *ms, int a, int b, int c) {
    if (ms->index_count + 3 >= F3D_MAX_INDICES) return;
    if (ms->index_count + 3 >= ms->index_cap) {
        ms->index_cap *= 2;
        if (ms->index_cap > F3D_MAX_INDICES) ms->index_cap = F3D_MAX_INDICES;
        ms->indices = (uint16_t *)realloc(ms->indices, (size_t)ms->index_cap * sizeof(uint16_t));
    }
    ms->indices[ms->index_count++] = (uint16_t)a;
    ms->indices[ms->index_count++] = (uint16_t)b;
    ms->indices[ms->index_count++] = (uint16_t)c;
}

static void mesh_add_flat_tri(
    F3dMesh *ms, Vec3 a, Vec3 b, Vec3 c,
    float u0, float v0, float u1, float v1, float u2, float v2,
    float r, float g, float bl
) {
    Vec3 n = v3_norm(v3_cross(v3_sub(b, a), v3_sub(c, a)));
    int i0 = mesh_push_v(ms, a, n, u0, v0, r, g, bl);
    int i1 = mesh_push_v(ms, b, n, u1, v1, r, g, bl);
    int i2 = mesh_push_v(ms, c, n, u2, v2, r, g, bl);
    mesh_push_tri(ms, i0, i1, i2);
}

static void mesh_add_flat_quad(
    F3dMesh *ms, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
    float u0, float v0, float u1, float v1,
    float r, float g, float bl
) {
    mesh_add_flat_tri(ms, a, b, c, u0, v0, u1, v0, u1, v1, r, g, bl);
    mesh_add_flat_tri(ms, a, c, d, u0, v0, u1, v1, u0, v1, r, g, bl);
}

static void mesh_add_bevel_box(
    F3dMesh *ms, Vec3 center, Vec3 half, float bevel,
    float r, float g, float bl
) {
    float hx = half.x, hy = half.y, hz = half.z;
    float b = fminf(bevel, fminf(hx, fminf(hy, hz)) * 0.42f);
    float ix = hx - b, iy = hy - b, iz = hz - b;

    // 6 main outer faces (beveled frame inset)
    // +Y top
    mesh_add_flat_quad(ms,
        v3_add(center, v3(-ix, hy, -iz)), v3_add(center, v3(-ix, hy, iz)),
        v3_add(center, v3(ix, hy, iz)), v3_add(center, v3(ix, hy, -iz)),
        0.0f, 0.0f, 1.0f, 1.0f, r, g, bl);
    // -Y bottom
    mesh_add_flat_quad(ms,
        v3_add(center, v3(-ix, -hy, iz)), v3_add(center, v3(-ix, -hy, -iz)),
        v3_add(center, v3(ix, -hy, -iz)), v3_add(center, v3(ix, -hy, iz)),
        0.0f, 0.0f, 1.0f, 1.0f, r * 0.65f, g * 0.65f, bl * 0.65f);
    // +X front
    mesh_add_flat_quad(ms,
        v3_add(center, v3(hx, -iy, iz)), v3_add(center, v3(hx, -iy, -iz)),
        v3_add(center, v3(hx, iy, -iz)), v3_add(center, v3(hx, iy, iz)),
        0.0f, 0.0f, 1.0f, 1.0f, r * 0.92f, g * 0.92f, bl * 0.92f);
    // -X back
    mesh_add_flat_quad(ms,
        v3_add(center, v3(-hx, -iy, -iz)), v3_add(center, v3(-hx, -iy, iz)),
        v3_add(center, v3(-hx, iy, iz)), v3_add(center, v3(-hx, iy, -iz)),
        0.0f, 0.0f, 1.0f, 1.0f, r * 0.85f, g * 0.85f, bl * 0.85f);
    // +Z right
    mesh_add_flat_quad(ms,
        v3_add(center, v3(-ix, -iy, hz)), v3_add(center, v3(ix, -iy, hz)),
        v3_add(center, v3(ix, iy, hz)), v3_add(center, v3(-ix, iy, hz)),
        0.0f, 0.0f, 1.0f, 1.0f, r * 0.9f, g * 0.9f, bl * 0.9f);
    // -Z left
    mesh_add_flat_quad(ms,
        v3_add(center, v3(ix, -iy, -hz)), v3_add(center, v3(-ix, -iy, -hz)),
        v3_add(center, v3(-ix, iy, -hz)), v3_add(center, v3(ix, iy, -hz)),
        0.0f, 0.0f, 1.0f, 1.0f, r * 0.9f, g * 0.9f, bl * 0.9f);

    if (b > 0.002f) {
        float cr = r * 1.05f, cg = g * 1.05f, cb = bl * 1.05f;
        // 4 top chamfers
        mesh_add_flat_quad(ms,
            v3_add(center, v3(ix, hy, -iz)), v3_add(center, v3(ix, hy, iz)),
            v3_add(center, v3(hx, iy, iz)), v3_add(center, v3(hx, iy, -iz)),
            0.0f, 0.0f, 1.0f, 0.2f, cr, cg, cb);
        mesh_add_flat_quad(ms,
            v3_add(center, v3(-ix, hy, iz)), v3_add(center, v3(-ix, hy, -iz)),
            v3_add(center, v3(-hx, iy, -iz)), v3_add(center, v3(-hx, iy, iz)),
            0.0f, 0.0f, 1.0f, 0.2f, cr, cg, cb);
        mesh_add_flat_quad(ms,
            v3_add(center, v3(-ix, hy, iz)), v3_add(center, v3(-ix, iy, hz)),
            v3_add(center, v3(ix, iy, hz)), v3_add(center, v3(ix, hy, iz)),
            0.0f, 0.0f, 1.0f, 0.2f, cr, cg, cb);
        mesh_add_flat_quad(ms,
            v3_add(center, v3(ix, hy, -iz)), v3_add(center, v3(ix, iy, -hz)),
            v3_add(center, v3(-ix, iy, -hz)), v3_add(center, v3(-ix, hy, -iz)),
            0.0f, 0.0f, 1.0f, 0.2f, cr, cg, cb);
        // 4 vertical corner chamfers
        mesh_add_flat_quad(ms,
            v3_add(center, v3(hx, -iy, iz)), v3_add(center, v3(hx, iy, iz)),
            v3_add(center, v3(ix, iy, hz)), v3_add(center, v3(ix, -iy, hz)),
            0.0f, 0.0f, 0.2f, 1.0f, cr * 0.92f, cg * 0.92f, cb * 0.92f);
        mesh_add_flat_quad(ms,
            v3_add(center, v3(ix, -iy, -hz)), v3_add(center, v3(ix, iy, -hz)),
            v3_add(center, v3(hx, iy, -iz)), v3_add(center, v3(hx, -iy, -iz)),
            0.0f, 0.0f, 0.2f, 1.0f, cr * 0.92f, cg * 0.92f, cb * 0.92f);
        mesh_add_flat_quad(ms,
            v3_add(center, v3(-ix, -iy, hz)), v3_add(center, v3(-ix, iy, hz)),
            v3_add(center, v3(-hx, iy, iz)), v3_add(center, v3(-hx, -iy, iz)),
            0.0f, 0.0f, 0.2f, 1.0f, cr * 0.92f, cg * 0.92f, cb * 0.92f);
        mesh_add_flat_quad(ms,
            v3_add(center, v3(-hx, -iy, -iz)), v3_add(center, v3(-hx, iy, -iz)),
            v3_add(center, v3(-ix, iy, -hz)), v3_add(center, v3(-ix, -iy, -hz)),
            0.0f, 0.0f, 0.2f, 1.0f, cr * 0.92f, cg * 0.92f, cb * 0.92f);
    }
}

// Smooth curved stone/metal arch spanning Z around center.x (for Portals, Forges, Ribs)
static void mesh_add_curved_arch(
    F3dMesh *ms, Vec3 base_center, float span_z, float arch_h, float depth_x, float tube_r,
    int segs, float r, float g, float b
) {
    int ring_pts = 8;
    int base = ms->vert_count;
    int stride = ring_pts + 1;
    for (int i = 0; i <= segs; i++) {
        float t = (float)i / (float)segs;
        float theta = t * (float)M_PI; // 0 (+Z side) .. PI (-Z side)
        float cz = cosf(theta) * span_z;
        float cy = sinf(theta) * arch_h;
        float nz = cosf(theta);
        float ny = sinf(theta);
        for (int j = 0; j <= ring_pts; j++) {
            float u = (float)j / (float)ring_pts;
            float phi = u * 2.0f * (float)M_PI;
            float cp = cosf(phi), sp = sinf(phi);
            Vec3 n = v3_norm(v3(cp * depth_x, ny * sp * tube_r, nz * sp * tube_r));
            Vec3 p = v3(
                base_center.x + cp * depth_x,
                base_center.y + cy + ny * sp * tube_r,
                base_center.z + cz + nz * sp * tube_r
            );
            mesh_push_v(ms, p, n, u, t * 3.0f, r, g, b);
        }
    }
    for (int i = 0; i < segs; i++) {
        for (int j = 0; j < ring_pts; j++) {
            int p0 = base + i * stride + j;
            int p1 = p0 + 1;
            int p2 = base + (i + 1) * stride + j;
            int p3 = p2 + 1;
            mesh_push_tri(ms, p0, p2, p1);
            mesh_push_tri(ms, p1, p2, p3);
        }
    }
}

// Smooth curved cylindrical armor plate / visor wrapping around the hero torso or face
static void mesh_add_curved_plate(
    F3dMesh *ms, Vec3 center, float rad_x, float rad_z, float height,
    float yaw_ctr, float yaw_span, float thick, int segs, float r, float g, float b
) {
    float hy = height * 0.5f;
    for (int i = 0; i < segs; i++) {
        float t0 = (float)i / (float)segs - 0.5f;
        float t1 = (float)(i + 1) / (float)segs - 0.5f;
        float a0 = yaw_ctr + t0 * yaw_span;
        float a1 = yaw_ctr + t1 * yaw_span;
        float c0 = cosf(a0), s0 = sinf(a0), c1 = cosf(a1), s1 = sinf(a1);
        float bulge0 = 1.0f + 0.08f * cosf(t0 * (float)M_PI);
        float bulge1 = 1.0f + 0.08f * cosf(t1 * (float)M_PI);
        Vec3 o0b = v3(center.x + c0 * (rad_x + thick) * bulge0, center.y - hy, center.z + s0 * (rad_z + thick) * bulge0);
        Vec3 o1b = v3(center.x + c1 * (rad_x + thick) * bulge1, center.y - hy, center.z + s1 * (rad_z + thick) * bulge1);
        Vec3 o0t = v3(center.x + c0 * rad_x * 0.96f * bulge0, center.y + hy, center.z + s0 * rad_z * 0.96f * bulge0);
        Vec3 o1t = v3(center.x + c1 * rad_x * 0.96f * bulge1, center.y + hy, center.z + s1 * rad_z * 0.96f * bulge1);
        Vec3 i0b = v3(center.x + c0 * rad_x, center.y - hy, center.z + s0 * rad_z);
        Vec3 i1b = v3(center.x + c1 * rad_x, center.y - hy, center.z + s1 * rad_z);
        Vec3 i0t = v3(center.x + c0 * rad_x * 0.92f, center.y + hy, center.z + s0 * rad_z * 0.92f);
        Vec3 i1t = v3(center.x + c1 * rad_x * 0.92f, center.y + hy, center.z + s1 * rad_z * 0.92f);
        float u0 = (float)i / (float)segs, u1 = (float)(i + 1) / (float)segs;
        mesh_add_flat_quad(ms, o0b, o1b, o1t, o0t, u0, 0, u1, 1, r, g, b);
        mesh_add_flat_quad(ms, i1b, i0b, i0t, i1t, u0, 0, u1, 1, r * 0.7f, g * 0.7f, b * 0.7f);
        mesh_add_flat_quad(ms, o0t, o1t, i1t, i0t, u0, 0, u1, 0.25f, r * 1.08f, g * 1.08f, b * 1.08f);
        mesh_add_flat_quad(ms, i0b, i1b, o1b, o0b, u0, 0, u1, 0.25f, r * 0.65f, g * 0.65f, b * 0.65f);
        if (i == 0) mesh_add_flat_quad(ms, i0b, o0b, o0t, i0t, 0, 0, 1, 1, r * 0.85f, g * 0.85f, b * 0.85f);
        if (i == segs - 1) mesh_add_flat_quad(ms, o1b, i1b, i1t, o1t, 0, 0, 1, 1, r * 0.85f, g * 0.85f, b * 0.85f);
    }
}

typedef struct {
    Vec3 pos;
    float rx, rz;
    float r, g, b;
    float twist;
} LoftRing;

static void mesh_add_loft(
    F3dMesh *ms, const LoftRing *rings, int num_rings, int segs,
    int cap_bot, int cap_top, float flute_amp, int flute_freq
) {
    int stride = segs + 1;
    int base = ms->vert_count;
    for (int i = 0; i < num_rings; i++) {
        const LoftRing *rg = &rings[i];
        float vcoord = (float)i / (float)(num_rings - 1);
        float dy = (i < num_rings - 1) ? (rings[i + 1].pos.y - rg->pos.y) : (rg->pos.y - rings[i - 1].pos.y);
        float dr = (i < num_rings - 1) ? ((rings[i + 1].rx + rings[i + 1].rz - rg->rx - rg->rz) * 0.5f)
                                       : ((rg->rx + rg->rz - rings[i - 1].rx - rings[i - 1].rz) * 0.5f);
        for (int s = 0; s <= segs; s++) {
            float u = (float)s / (float)segs;
            float ang = u * 2.0f * (float)M_PI + rg->twist;
            float mod = 1.0f + flute_amp * cosf(ang * (float)flute_freq);
            float lx = cosf(ang) * rg->rx * mod;
            float lz = sinf(ang) * rg->rz * mod;
            Vec3 p = v3(rg->pos.x + lx, rg->pos.y, rg->pos.z + lz);
            Vec3 n = v3_norm(v3(cosf(ang) * dy, -dr * 0.9f, sinf(ang) * dy));
            mesh_push_v(ms, p, n, u, vcoord, rg->r, rg->g, rg->b);
        }
    }
    for (int i = 0; i < num_rings - 1; i++) {
        for (int s = 0; s < segs; s++) {
            int a = base + i * stride + s;
            int b = a + 1;
            int c = base + (i + 1) * stride + s;
            int d = c + 1;
            mesh_push_tri(ms, a, c, b);
            mesh_push_tri(ms, b, c, d);
        }
    }
    if (cap_bot) {
        const LoftRing *r0 = &rings[0];
        int ctr = mesh_push_v(ms, r0->pos, v3(0, -1, 0), 0.5f, 0.5f, r0->r * 0.7f, r0->g * 0.7f, r0->b * 0.7f);
        for (int s = 0; s < segs; s++) {
            mesh_push_tri(ms, ctr, base + s, base + s + 1);
        }
    }
    if (cap_top) {
        const LoftRing *rt = &rings[num_rings - 1];
        int top_base = base + (num_rings - 1) * stride;
        int ctr = mesh_push_v(ms, rt->pos, v3(0, 1, 0), 0.5f, 0.5f, rt->r, rt->g, rt->b);
        for (int s = 0; s < segs; s++) {
            mesh_push_tri(ms, ctr, top_base + s + 1, top_base + s);
        }
    }
}

static void mesh_add_ellipsoid(
    F3dMesh *ms, Vec3 center, Vec3 rad, int stacks, int slices,
    float r, float g, float b, float displace_amp, int displace_freq
) {
    int base = ms->vert_count;
    int stride = slices + 1;
    for (int st = 0; st <= stacks; st++) {
        float v = (float)st / (float)stacks;
        float phi = v * (float)M_PI;
        float sp = sinf(phi), cp = cosf(phi);
        for (int sl = 0; sl <= slices; sl++) {
            float u = (float)sl / (float)slices;
            float th = u * 2.0f * (float)M_PI;
            float disp = 1.0f + displace_amp * sinf(th * displace_freq) * sp;
            Vec3 unit = v3(sp * cosf(th), cp, sp * sinf(th));
            Vec3 p = v3(center.x + unit.x * rad.x * disp, center.y + unit.y * rad.y * disp, center.z + unit.z * rad.z * disp);
            float ao = 0.72f + 0.28f * clampf(unit.y * 0.5f + 0.5f, 0.0f, 1.0f);
            mesh_push_v(ms, p, unit, u, v, r * ao, g * ao, b * ao);
        }
    }
    for (int st = 0; st < stacks; st++) {
        for (int sl = 0; sl < slices; sl++) {
            int a = base + st * stride + sl;
            int b1 = a + 1;
            int c = base + (st + 1) * stride + sl;
            int d = c + 1;
            mesh_push_tri(ms, a, b1, c);
            mesh_push_tri(ms, b1, d, c);
        }
    }
}

static void mesh_add_torus(
    F3dMesh *ms, Vec3 center, float R, float r_tube, int maj_segs, int min_segs,
    int tilt_x, float r, float g, float bl
) {
    int base = ms->vert_count;
    int stride = min_segs + 1;
    for (int i = 0; i <= maj_segs; i++) {
        float u = (float)i / (float)maj_segs;
        float a = u * 2.0f * (float)M_PI;
        float ca = cosf(a), sa = sinf(a);
        for (int j = 0; j <= min_segs; j++) {
            float v = (float)j / (float)min_segs;
            float b = v * 2.0f * (float)M_PI;
            float cb = cosf(b), sb = sinf(b);
            float rad = R + r_tube * cb;
            Vec3 n = tilt_x ? v3(sb, ca * cb, sa * cb) : v3(ca * cb, sb, sa * cb);
            Vec3 p = tilt_x
                ? v3(center.x + r_tube * sb, center.y + rad * ca, center.z + rad * sa)
                : v3(center.x + rad * ca, center.y + r_tube * sb, center.z + rad * sa);
            mesh_push_v(ms, p, n, u * 4.0f, v, r, g, bl);
        }
    }
    for (int i = 0; i < maj_segs; i++) {
        for (int j = 0; j < min_segs; j++) {
            int p0 = base + i * stride + j;
            int p1 = p0 + 1;
            int p2 = base + (i + 1) * stride + j;
            int p3 = p2 + 1;
            if (tilt_x) {
                mesh_push_tri(ms, p0, p2, p1);
                mesh_push_tri(ms, p1, p2, p3);
            } else {
                mesh_push_tri(ms, p0, p1, p2);
                mesh_push_tri(ms, p1, p3, p2);
            }
        }
    }
}

static void mesh_add_crystal(
    F3dMesh *ms, Vec3 base_pos, float height, float rad, float tilt_x, float tilt_z,
    float r, float g, float b
) {
    Vec3 tip = v3(base_pos.x + tilt_x, base_pos.y + height, base_pos.z + tilt_z);
    Vec3 mid_c = v3(base_pos.x + tilt_x * 0.45f, base_pos.y + height * 0.42f, base_pos.z + tilt_z * 0.45f);
    Vec3 ringB[6], ringM[6];
    for (int i = 0; i < 6; i++) {
        float a = (float)i * (float)M_PI / 3.0f;
        ringB[i] = v3(base_pos.x + cosf(a) * rad * 0.72f, base_pos.y, base_pos.z + sinf(a) * rad * 0.72f);
        ringM[i] = v3(mid_c.x + cosf(a) * rad, mid_c.y, mid_c.z + sinf(a) * rad);
    }
    for (int i = 0; i < 6; i++) {
        int nxt = (i + 1) % 6;
        if (height >= 0.0f) {
            mesh_add_flat_quad(ms, ringB[i], ringM[i], ringM[nxt], ringB[nxt], 0, 0, 1, 1, r * 0.85f, g * 0.85f, b * 0.85f);
            mesh_add_flat_tri(ms, ringM[i], tip, ringM[nxt], 0, 0, 0.5f, 1, 1, 0, r * 1.15f, g * 1.15f, b * 1.15f);
        } else {
            mesh_add_flat_quad(ms, ringB[nxt], ringM[nxt], ringM[i], ringB[i], 0, 0, 1, 1, r * 0.85f, g * 0.85f, b * 0.85f);
            mesh_add_flat_tri(ms, ringM[nxt], tip, ringM[i], 0, 0, 0.5f, 1, 1, 0, r * 1.15f, g * 1.15f, b * 1.15f);
        }
    }
}

static void mesh_add_wing(F3dMesh *ms, float side_z, float scale, float r, float g, float b) {
    // 8 layered tapered 3D feathers fanning outward along -Z/+Z and back -X
    for (int f = 0; f < 8; f++) {
        float t = f / 7.0f;
        float w = (0.14f + (1.0f - t) * 0.06f) * scale;
        float thk = 0.032f * scale;
        float sweep_y = (0.55f - t * 0.95f) * scale;
        float spread_z = side_z * (0.28f + (1.0f - t * 0.45f) * 1.35f) * scale;
        float sweep_x = -(0.35f + t * 0.42f) * scale;
        Vec3 root = v3(-0.18f * scale, 0.25f * scale - t * 0.25f * scale, side_z * 0.14f * scale);
        Vec3 tip = v3(root.x + sweep_x, root.y + sweep_y, root.z + spread_z);
        Vec3 mid = v3_mul(v3_add(root, tip), 0.52f);
        mid.y += 0.12f * scale;

        Vec3 up = v3(0, thk, 0);
        Vec3 chord = v3(-w * 0.4f, w * 0.85f, side_z * w * 0.2f);
        float shade = 0.82f + 0.18f * (1.0f - t);
        // Upper and lower tapered feather diamond
        mesh_add_flat_quad(ms,
            v3_add(root, up), v3_add(mid, chord),
            v3_add(tip, v3(0, 0.01f, 0)), v3_sub(mid, chord),
            0, 0, 1, 1, r * shade, g * shade, b * shade);
        mesh_add_flat_quad(ms,
            v3_sub(mid, chord), v3_add(tip, v3(0, -0.01f, 0)),
            v3_add(mid, chord), v3_sub(root, up),
            0, 0, 1, 1, r * shade * 0.72f, g * shade * 0.72f, b * shade * 0.72f);
    }
}

static void f3d_write_str(FILE *f, const char *s) {
    uint16_t len = (uint16_t)strlen(s);
    fwrite(&len, sizeof(uint16_t), 1, f);
    if (len > 0) fwrite(s, 1, len, f);
}

static int f3d_save(const char *path, const F3dModel *m) {
    FILE *f = fopen(path, "wb");
    if (!f) return -1;
    fwrite("F3D1", 1, 4, f);
    fwrite(&m->mat_count, sizeof(int32_t), 1, f);
    for (int i = 0; i < m->mat_count; i++) {
        const F3dMat *mt = &m->mats[i];
        f3d_write_str(f, mt->id);
        f3d_write_str(f, mt->diffuse);
        f3d_write_str(f, mt->specular);
        f3d_write_str(f, mt->emissive);
        fwrite(mt->kd, sizeof(float), 4, f);
        fwrite(mt->ks, sizeof(float), 4, f);
        fwrite(mt->ke, sizeof(float), 4, f);
        fwrite(&mt->shininess, sizeof(float), 1, f);
    }
    fwrite(&m->mesh_count, sizeof(int32_t), 1, f);
    for (int i = 0; i < m->mesh_count; i++) {
        const F3dMesh *ms = &m->meshes[i];
        f3d_write_str(f, ms->id);
        fwrite(&ms->mat_idx, sizeof(int32_t), 1, f);
        fwrite(&ms->vert_count, sizeof(int32_t), 1, f);
        if (ms->vert_count > 0) fwrite(ms->verts, sizeof(float), (size_t)ms->vert_count * 12U, f);
        fwrite(&ms->index_count, sizeof(int32_t), 1, f);
        if (ms->index_count > 0) fwrite(ms->indices, sizeof(uint16_t), (size_t)ms->index_count, f);
    }
    fwrite(&m->node_count, sizeof(int32_t), 1, f);
    for (int i = 0; i < m->node_count; i++) {
        const F3dNode *nd = &m->nodes[i];
        f3d_write_str(f, nd->id);
        fwrite(&nd->parent_idx, sizeof(int32_t), 1, f);
        fwrite(&nd->tx, sizeof(float), 1, f);
        fwrite(&nd->ty, sizeof(float), 1, f);
        fwrite(&nd->tz, sizeof(float), 1, f);
        fwrite(&nd->qx, sizeof(float), 1, f);
        fwrite(&nd->qy, sizeof(float), 1, f);
        fwrite(&nd->qz, sizeof(float), 1, f);
        fwrite(&nd->qw, sizeof(float), 1, f);
        fwrite(&nd->sx, sizeof(float), 1, f);
        fwrite(&nd->sy, sizeof(float), 1, f);
        fwrite(&nd->sz, sizeof(float), 1, f);
        fwrite(&nd->mesh_idx, sizeof(int32_t), 1, f);
    }
    fclose(f);
    return 0;
}

// =========================================================================
// SCULPTED GAME 3D MODELS
// =========================================================================

static void sculpt_hero_race(const char *out_path, int race) {
    F3dModel m;
    f3d_init(&m);

    char kd[128], ks[128], ke[128];
    snprintf(kd, sizeof(kd), "textures/races/race_%d_d.png", race);
    snprintf(ks, sizeof(ks), "textures/races/race_%d_s.png", race);
    snprintf(ke, sizeof(ke), "textures/races/race_%d_e.png", race);
    RGB pri = race_primary_c(race);
    RGB acc = race_accent_c(race);
    float nr = pri.r / 255.0f, ng = pri.g / 255.0f, nb = pri.b / 255.0f;
    float ar = acc.r / 255.0f, ag = acc.g / 255.0f, ab = acc.b / 255.0f;

    int matArmor = f3d_add_mat(&m, "hero_armor", kd, ks, ke,
        rgb(1.0f, 1.0f, 1.0f), rgb(1.0f, 1.0f, 1.0f), rgb(ar * 0.42f, ag * 0.42f, ab * 0.48f), 36.0f);
    int matTrim = f3d_add_mat(&m, "hero_trim", kd, ks, ke,
        rgb(lerpf(nr, ar, 0.62f), lerpf(ng, ag, 0.62f), lerpf(nb, ab, 0.62f)),
        rgb(1.0f, 0.96f, 0.88f), rgb(ar * 0.68f, ag * 0.68f, ab * 0.72f), 52.0f);

    int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);

    // 1. Sculpted Heroic Cuirass Torso + Stacked Armor Plates + Core Crystal + Tassets + Cape
    int meshTorso = f3d_add_mesh(&m, "torso_mesh", matArmor);
    F3dMesh *pt = &m.meshes[meshTorso];
    LoftRing torso_r[8] = {
        {v3(0, -0.06f, 0), 0.36f, 0.44f, 0.86f, 0.86f, 0.90f, 0},
        {v3(0, 0.14f, 0), 0.31f, 0.38f, 0.92f, 0.92f, 0.96f, 0},
        {v3(0, 0.36f, 0), 0.36f, 0.46f, 0.98f, 0.98f, 1.00f, 0},
        {v3(0, 0.64f, 0), 0.46f, 0.62f, 1.00f, 1.00f, 1.00f, 0},
        {v3(0, 0.90f, 0), 0.48f, 0.66f, 1.00f, 1.00f, 1.00f, 0},
        {v3(0, 1.04f, 0), 0.36f, 0.48f, 0.96f, 0.96f, 0.98f, 0},
        {v3(0, 1.13f, 0), 0.24f, 0.28f, 0.92f, 0.92f, 0.95f, 0},
        {v3(0, 1.18f, 0), 0.18f, 0.20f, 0.88f, 0.88f, 0.92f, 0}
    };
    mesh_add_loft(pt, torso_r, 8, 18, 1, 1, 0.07f, 6);

    // Curved belt torus, sculpted hip armor tassets & contoured breastplate + glowing Reactor Crystal
    mesh_add_torus(pt, v3(0, 0.16f, 0), 0.39f, 0.07f, 18, 6, 0, ar, ag, ab);
    mesh_add_ellipsoid(pt, v3(0.36f, 0.16f, 0), v3(0.10f, 0.12f, 0.16f), 6, 10, 1.0f, 0.92f, 0.55f, 0, 1);
    mesh_add_curved_plate(pt, v3(0, 0.0f, 0), 0.41f, 0.49f, 0.34f, (float)M_PI * 0.5f, 1.05f, 0.07f, 6, ar * 0.95f, ag * 0.95f, ab * 0.95f);
    mesh_add_curved_plate(pt, v3(0, 0.0f, 0), 0.41f, 0.49f, 0.34f, -(float)M_PI * 0.5f, 1.05f, 0.07f, 6, ar * 0.95f, ag * 0.95f, ab * 0.95f);
    mesh_add_curved_plate(pt, v3(0.03f, 0.72f, 0), 0.44f, 0.58f, 0.46f, 0.0f, 1.75f, 0.09f, 10, ar, ag, ab);
    mesh_add_crystal(pt, v3(0.50f, 0.54f, 0), 0.34f, 0.13f, 0.04f, 0, 1.0f, 1.0f, 1.0f);
    mesh_add_torus(pt, v3(0, 1.08f, 0), 0.28f, 0.075f, 16, 6, 0, ar, ag, ab);

    // Stacked Double-Tiered Curved Pauldrons + shoulder crests
    for (int s = -1; s <= 1; s += 2) {
        mesh_add_ellipsoid(pt, v3(0, 0.98f, s * 0.66f), v3(0.34f, 0.26f, 0.32f), 8, 12, ar, ag, ab, 0.07f, 4);
        mesh_add_ellipsoid(pt, v3(0, 0.80f, s * 0.72f), v3(0.26f, 0.16f, 0.24f), 6, 10, 0.92f, 0.94f, 0.98f, 0.04f, 3);
        if (race == 1 || race == 0 || race == 3) {
            mesh_add_crystal(pt, v3(-0.04f, 1.12f, s * 0.76f), 0.42f, 0.10f, -0.08f, s * 0.18f, 1.0f, 0.94f, 0.85f);
        }
    }

    // Flowing Multi-Tier Cape / Wind-Scarf attached to upper back
    if (race != 5) {
        float capeW = (race == 4) ? 0.28f : 0.66f;
        LoftRing cape_r[5] = {
            {v3(-0.36f, 1.00f, 0), 0.08f, 0.44f, 0.95f, 0.95f, 1.0f, 0},
            {v3(-0.54f, 0.56f, 0), 0.09f, capeW * 0.82f, 0.90f, 0.90f, 0.96f, 0},
            {v3(-0.72f, 0.05f, 0), 0.08f, capeW * 0.96f, 0.86f, 0.86f, 0.94f, 0},
            {v3(-0.88f, -0.45f, 0), 0.06f, capeW * 1.10f, 0.82f, 0.82f, 0.90f, 0},
            {v3(-0.98f, -0.78f, 0), 0.04f, capeW * 1.18f, 0.76f, 0.78f, 0.88f, 0}
        };
        mesh_add_loft(pt, cape_r, 5, 14, 1, 1, 0.05f, 6);
    }
    int torsoNode = f3d_add_node(&m, "torso", root, 0, 1.18f, 0, meshTorso);

    // 2. Detailed Sculpted Head, Curved Helm Visor, Glowing Eyes & Race Silhouettes
    int meshHead = f3d_add_mesh(&m, "head_mesh", matTrim);
    F3dMesh *ph = &m.meshes[meshHead];
    mesh_add_ellipsoid(ph, v3(0.02f, 0.30f, 0), v3(0.35f, 0.36f, 0.33f), 12, 16, 0.98f, 0.98f, 1.0f, 0.025f, 4);
    // Contoured Curved Jaw Guard & Curved Brow Crown Visor
    mesh_add_curved_plate(ph, v3(0.02f, 0.16f, 0), 0.34f, 0.31f, 0.18f, 0.0f, 2.25f, 0.05f, 8, ar, ag, ab);
    mesh_add_curved_plate(ph, v3(0.03f, 0.42f, 0), 0.36f, 0.34f, 0.09f, 0.0f, 2.15f, 0.06f, 8, ar, ag, ab);
    // Luminous Sculpted Glowing Eyes
    mesh_add_ellipsoid(ph, v3(0.32f, 0.32f, 0.12f), v3(0.07f, 0.045f, 0.07f), 6, 8, 1.0f, 1.0f, 1.0f, 0, 1);
    mesh_add_ellipsoid(ph, v3(0.32f, 0.32f, -0.12f), v3(0.07f, 0.045f, 0.07f), 6, 8, 1.0f, 1.0f, 1.0f, 0, 1);

    if (race == 0) { // Shark: Hydrodynamic snout helm, serrated teeth crest, giant dorsal fin
        mesh_add_ellipsoid(ph, v3(0.28f, 0.24f, 0), v3(0.32f, 0.18f, 0.26f), 10, 14, 0.96f, 0.98f, 1.0f, 0.04f, 6);
        LoftRing fin_r[5] = {
            {v3(-0.06f, 0.52f, 0), 0.32f, 0.065f, 0.95f, 0.98f, 1.0f, 0},
            {v3(-0.18f, 0.78f, 0), 0.24f, 0.050f, 1.0f, 1.0f, 1.0f, 0},
            {v3(-0.30f, 1.04f, 0), 0.15f, 0.036f, 1.0f, 1.0f, 1.0f, 0},
            {v3(-0.40f, 1.24f, 0), 0.07f, 0.022f, 1.0f, 1.0f, 1.0f, 0},
            {v3(-0.46f, 1.36f, 0), 0.02f, 0.012f, 1.0f, 1.0f, 1.0f, 0}
        };
        mesh_add_loft(ph, fin_r, 5, 12, 1, 1, 0, 1);
    } else if (race == 1) { // Warrior: Swept Curved Spartan Crest + Twin Curved Horns
        mesh_add_curved_plate(ph, v3(-0.02f, 0.64f, 0), 0.34f, 0.08f, 0.20f, 0.0f, 2.2f, 0.04f, 8, 1.0f, 0.85f, 0.28f);
        for (int s = -1; s <= 1; s += 2) {
            LoftRing hr[5] = {
                {v3(0.02f, 0.44f, s * 0.28f), 0.10f, 0.10f, 0.9f, 0.82f, 0.55f, 0},
                {v3(0.06f, 0.62f, s * 0.46f), 0.08f, 0.08f, 0.96f, 0.88f, 0.65f, 0},
                {v3(0.16f, 0.84f, s * 0.52f), 0.055f, 0.055f, 1.0f, 0.94f, 0.78f, 0},
                {v3(0.30f, 1.04f, s * 0.38f), 0.032f, 0.032f, 1.0f, 0.98f, 0.90f, 0},
                {v3(0.38f, 1.14f, s * 0.24f), 0.015f, 0.015f, 1.0f, 1.0f, 0.98f, 0}
            };
            mesh_add_loft(ph, hr, 5, 12, 1, 1, 0, 1);
        }
    } else if (race == 2) { // Mage: Wide rune wizard hat + floating cryo halo crystal crown
        LoftRing hat_r[6] = {
            {v3(0, 0.48f, 0), 0.74f, 0.74f, 0.90f, 0.95f, 1.0f, 0},
            {v3(0, 0.55f, 0), 0.36f, 0.36f, 0.96f, 0.98f, 1.0f, 0},
            {v3(-0.05f, 0.82f, 0), 0.26f, 0.26f, 1.0f, 1.0f, 1.0f, 0},
            {v3(-0.14f, 1.10f, 0), 0.16f, 0.16f, 1.0f, 1.0f, 1.0f, 0},
            {v3(-0.28f, 1.32f, 0), 0.07f, 0.07f, 1.0f, 1.0f, 1.0f, 0},
            {v3(-0.38f, 1.42f, 0), 0.02f, 0.02f, 1.0f, 1.0f, 1.0f, 0}
        };
        mesh_add_loft(ph, hat_r, 6, 16, 1, 1, 0.04f, 6);
        mesh_add_torus(ph, v3(0, 0.57f, 0), 0.39f, 0.045f, 18, 6, 0, 0.55f, 0.95f, 1.0f);
        mesh_add_crystal(ph, v3(0.35f, 0.58f, 0), 0.34f, 0.09f, 0.08f, 0.0f, 0.6f, 0.96f, 1.0f);
    } else if (race == 3) { // Vampire: Curved Swept Gothic Winged Collar + Sanguine Ruby Crest
        mesh_add_curved_plate(ph, v3(-0.08f, 0.12f, 0), 0.38f, 0.38f, 0.42f, (float)M_PI, 2.35f, 0.045f, 10, 0.96f, 0.18f, 0.34f);
        mesh_add_crystal(ph, v3(0.06f, 0.64f, 0), 0.34f, 0.11f, 0, 0, 1.0f, 0.18f, 0.36f);
    } else if (race == 5) { // Angel: Crown diadem + radiant floating Golden Halo
        mesh_add_torus(ph, v3(0, 0.66f, 0), 0.32f, 0.04f, 18, 6, 0, 1.0f, 0.92f, 0.48f);
        mesh_add_torus(ph, v3(0, 0.90f, 0), 0.42f, 0.055f, 20, 8, 0, 1.0f, 0.96f, 0.62f);
    }
    f3d_add_node(&m, "head", torsoNode, 0, 1.18f, 0, meshHead);

    // 3. Articulated Rabbit Ears OR Angel/Vampire Dual-Layered Wings
    if (race == 4) {
        int meshEarL = f3d_add_mesh(&m, "ear_l_mesh", matTrim);
        LoftRing el_r[5] = {
            {v3(0, 0, 0), 0.085f, 0.065f, 0.95f, 0.92f, 0.96f, 0},
            {v3(-0.04f, 0.30f, -0.04f), 0.11f, 0.06f, 1.0f, 0.95f, 0.98f, 0},
            {v3(-0.10f, 0.60f, -0.06f), 0.095f, 0.045f, 1.0f, 0.92f, 0.95f, 0},
            {v3(-0.18f, 0.86f, -0.08f), 0.06f, 0.03f, 1.0f, 0.88f, 0.92f, 0},
            {v3(-0.24f, 1.02f, -0.10f), 0.02f, 0.015f, 1.0f, 0.85f, 0.90f, 0}
        };
        mesh_add_loft(&m.meshes[meshEarL], el_r, 5, 12, 1, 1, 0, 1);
        f3d_add_node(&m, "ear_l", torsoNode, 0, 1.66f, -0.16f, meshEarL);

        int meshEarR = f3d_add_mesh(&m, "ear_r_mesh", matTrim);
        LoftRing er_r[5] = {
            {v3(0, 0, 0), 0.085f, 0.065f, 0.95f, 0.92f, 0.96f, 0},
            {v3(-0.04f, 0.30f, 0.04f), 0.11f, 0.06f, 1.0f, 0.95f, 0.98f, 0},
            {v3(-0.10f, 0.60f, 0.06f), 0.095f, 0.045f, 1.0f, 0.92f, 0.95f, 0},
            {v3(-0.18f, 0.86f, 0.08f), 0.06f, 0.03f, 1.0f, 0.88f, 0.92f, 0},
            {v3(-0.24f, 1.02f, 0.10f), 0.02f, 0.015f, 1.0f, 0.85f, 0.90f, 0}
        };
        mesh_add_loft(&m.meshes[meshEarR], er_r, 5, 12, 1, 1, 0, 1);
        f3d_add_node(&m, "ear_r", torsoNode, 0, 1.66f, 0.16f, meshEarR);
    }
    if (race == 5 || race == 3) {
        int meshWL = f3d_add_mesh(&m, "wing_l_mesh", matTrim);
        mesh_add_wing(&m.meshes[meshWL], -1.0f, race == 5 ? 1.25f : 0.95f,
            race == 5 ? 1.0f : 0.90f, race == 5 ? 0.98f : 0.25f, race == 5 ? 0.92f : 0.35f);
        mesh_add_wing(&m.meshes[meshWL], -1.0f, race == 5 ? 0.82f : 0.65f,
            ar, ag, ab);
        f3d_add_node(&m, "wing_l", torsoNode, -0.26f, 0.78f, -0.14f, meshWL);

        int meshWR = f3d_add_mesh(&m, "wing_r_mesh", matTrim);
        mesh_add_wing(&m.meshes[meshWR], 1.0f, race == 5 ? 1.25f : 0.95f,
            race == 5 ? 1.0f : 0.90f, race == 5 ? 0.98f : 0.25f, race == 5 ? 0.92f : 0.35f);
        mesh_add_wing(&m.meshes[meshWR], 1.0f, race == 5 ? 0.82f : 0.65f,
            ar, ag, ab);
        f3d_add_node(&m, "wing_r", torsoNode, -0.26f, 0.78f, 0.14f, meshWR);
    }

    // 4. Sculpted Muscular Armored Arms, Elbow Guards & Gauntlets
    for (int side = 0; side < 2; side++) {
        float sz = (side == 0) ? -0.72f : 0.72f;
        const char *aname = (side == 0) ? "arm_l" : "arm_r";
        int mArm = f3d_add_mesh(&m, side == 0 ? "arm_l_mesh" : "arm_r_mesh", matArmor);
        F3dMesh *pa = &m.meshes[mArm];
        LoftRing arm_r[6] = {
            {v3(0, 0.08f, 0), 0.18f, 0.18f, 0.98f, 0.98f, 1.0f, 0},
            {v3(0.02f, -0.22f, 0), 0.15f, 0.15f, 0.92f, 0.92f, 0.96f, 0},
            {v3(0.04f, -0.42f, 0), 0.17f, 0.16f, 1.00f, 1.00f, 1.00f, 0}, // Elbow guard
            {v3(0.07f, -0.66f, 0), 0.18f, 0.17f, 0.96f, 0.96f, 1.00f, 0}, // Gauntlet plate
            {v3(0.09f, -0.82f, 0), 0.14f, 0.13f, 0.90f, 0.90f, 0.94f, 0},
            {v3(0.09f, -0.92f, 0), 0.11f, 0.11f, 0.86f, 0.86f, 0.90f, 0}
        };
        mesh_add_loft(pa, arm_r, 6, 12, 1, 1, 0.06f, 4);
        mesh_add_bevel_box(pa, v3(0.09f, -0.62f, side == 0 ? -0.14f : 0.14f), v3(0.11f, 0.18f, 0.06f), 0.025f, ar, ag, ab);
        int armNode = f3d_add_node(&m, aname, torsoNode, 0.0f, 0.90f, sz, mArm);
        f3d_add_node(&m, side == 0 ? "shield_socket" : "weapon_socket", armNode, 0.12f, -0.86f, 0.0f, -1);
    }

    // 5. Sculpted Thigh Guards, Pointed Knee Cops, Fluted Greaves & Armored Sabatons
    for (int side = 0; side < 2; side++) {
        float sz = (side == 0) ? -0.28f : 0.28f;
        int mLeg = f3d_add_mesh(&m, side == 0 ? "leg_l_mesh" : "leg_r_mesh", matArmor);
        F3dMesh *pl = &m.meshes[mLeg];
        LoftRing leg_r[6] = {
            {v3(0, 0.04f, 0), 0.21f, 0.21f, 0.92f, 0.92f, 0.96f, 0},
            {v3(0.02f, -0.38f, 0), 0.18f, 0.18f, 0.88f, 0.88f, 0.94f, 0},
            {v3(0.04f, -0.62f, 0), 0.20f, 0.19f, 1.00f, 1.00f, 1.00f, 0}, // Knee joint
            {v3(0.02f, -0.92f, 0), 0.17f, 0.17f, 0.90f, 0.90f, 0.94f, 0},
            {v3(0.03f, -1.08f, 0), 0.18f, 0.17f, 0.86f, 0.86f, 0.90f, 0},
            {v3(0.06f, -1.17f, 0), 0.21f, 0.18f, 0.82f, 0.82f, 0.88f, 0}
        };
        mesh_add_loft(pl, leg_r, 6, 12, 1, 1, 0.05f, 4);
        // Sculpted Knee Cop + Heavy Toe Sabaton
        mesh_add_bevel_box(pl, v3(0.18f, -0.60f, 0), v3(0.09f, 0.12f, 0.13f), 0.03f, ar, ag, ab);
        mesh_add_bevel_box(pl, v3(0.14f, -1.09f, 0), v3(0.22f, 0.09f, 0.16f), 0.03f, ar * 0.9f, ag * 0.9f, ab * 0.9f);
        f3d_add_node(&m, side == 0 ? "leg_l" : "leg_r", root, 0.0f, 1.18f, sz, mLeg);
    }

    f3d_save(out_path, &m);
    f3d_free(&m);
}

static void sculpt_weapon(const char *out_path, int arch) {
    F3dModel m;
    f3d_init(&m);
    char kd[128], ks[128], ke[128];
    snprintf(kd, sizeof(kd), "textures/weapons/wpn_%d_d.png", arch);
    snprintf(ks, sizeof(ks), "textures/weapons/wpn_%d_s.png", arch);
    snprintf(ke, sizeof(ke), "textures/weapons/wpn_%d_e.png", arch);

    int matW = f3d_add_mat(&m, "wpn_mat", kd, ks, ke,
        rgb(1, 1, 1), rgb(1.0f, 0.98f, 0.92f),
        (arch >= 4 && arch <= 6) ? rgb(1.0f, 0.45f, 0.12f) : (arch >= 7 && arch <= 10 ? rgb(0.28f, 0.86f, 1.0f) : rgb(0.22f, 0.30f, 0.42f)),
        48.0f);
    int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
    int ms = f3d_add_mesh(&m, "weapon_mesh", matW);
    F3dMesh *pm = &m.meshes[ms];

    int is_shield = (arch >= 11 && arch <= 14);
    int is_staff = (arch >= 7 && arch <= 10);
    int is_hammer = (arch == 6 || arch == 2);

    if (is_shield) {
        float rw = (arch == 12) ? 0.72f : 0.56f;
        float rh = (arch == 12) ? 0.96f : 0.78f;
        // Curved armored shield body + metallic outer rim + central embossed gem
        mesh_add_bevel_box(pm, v3(0.06f, 0, 0), v3(0.08f, rh, rw), 0.04f, 0.95f, 0.95f, 1.0f);
        mesh_add_bevel_box(pm, v3(0.11f, 0, 0), v3(0.06f, rh * 0.74f, rw * 0.72f), 0.03f, 0.82f, 0.86f, 0.94f);
        mesh_add_crystal(pm, v3(0.12f, -0.18f, 0), 0.36f, 0.14f, 0.08f, 0.0f, 1.0f, 0.92f, 0.65f);
    } else if (is_staff) {
        LoftRing shaft[6] = {
            {v3(0, -0.35f, 0), 0.055f, 0.055f, 0.75f, 0.68f, 0.55f, 0.0f},
            {v3(0, 0.35f, 0), 0.05f, 0.05f, 0.85f, 0.80f, 0.72f, 0.6f},
            {v3(0, 1.05f, 0), 0.065f, 0.065f, 0.92f, 0.95f, 1.0f, 1.4f},
            {v3(0, 1.65f, 0), 0.09f, 0.09f, 0.98f, 1.0f, 1.0f, 2.2f},
            {v3(0, 1.92f, 0), 0.16f, 0.16f, 0.88f, 0.96f, 1.0f, 2.8f},
            {v3(0, 2.02f, 0), 0.04f, 0.04f, 1.0f, 1.0f, 1.0f, 3.0f}
        };
        mesh_add_loft(pm, shaft, 6, 12, 1, 1, 0.18f, 4);
        // 4 Rune Prongs + Levitating Ice Crystal
        for (int p = 0; p < 4; p++) {
            float a = p * (float)M_PI * 0.5f;
            mesh_add_crystal(pm, v3(cosf(a) * 0.18f, 1.95f, sinf(a) * 0.18f), 0.36f, 0.055f, cosf(a) * 0.10f, sinf(a) * 0.10f, 0.7f, 0.92f, 1.0f);
        }
        mesh_add_crystal(pm, v3(0, 2.06f, 0), 0.48f, 0.16f, 0, 0, 0.65f, 0.96f, 1.0f);
        mesh_add_torus(pm, v3(0, 2.22f, 0), 0.28f, 0.03f, 16, 6, 0, 0.75f, 0.95f, 1.0f);
    } else if (is_hammer) {
        LoftRing shaft[4] = {
            {v3(0, -0.35f, 0), 0.06f, 0.06f, 0.7f, 0.65f, 0.6f, 0},
            {v3(0, 0.45f, 0), 0.055f, 0.055f, 0.8f, 0.75f, 0.7f, 0},
            {v3(0, 1.45f, 0), 0.075f, 0.075f, 0.9f, 0.88f, 0.88f, 0},
            {v3(0, 2.02f, 0), 0.09f, 0.09f, 0.95f, 0.9f, 0.88f, 0}
        };
        mesh_add_loft(pm, shaft, 4, 10, 1, 1, 0.05f, 4);
        mesh_add_bevel_box(pm, v3(0.0f, 1.82f, 0), v3(0.46f, 0.28f, 0.28f), 0.07f, 1.0f, 0.92f, 0.88f);
        mesh_add_crystal(pm, v3(0.42f, 1.66f, 0), 0.32f, 0.12f, 0.15f, 0, 1.0f, 0.55f, 0.25f);
    } else {
        // Tapered fullered double-edge greatsword / katana / broadsword
        float bw = (arch == 5) ? 0.16f : (arch == 1 ? 0.07f : 0.11f);
        float len = (arch == 5 || arch == 2) ? 2.45f : (arch == 1 ? 1.55f : 2.05f);
        // Grip + Pommel
        LoftRing grip[3] = {
            {v3(0, -0.36f, 0), 0.085f, 0.085f, 0.95f, 0.82f, 0.4f, 0},
            {v3(0, -0.22f, 0), 0.048f, 0.048f, 0.7f, 0.55f, 0.38f, 0},
            {v3(0, 0.20f, 0), 0.052f, 0.052f, 0.75f, 0.6f, 0.42f, 0}
        };
        mesh_add_loft(pm, grip, 3, 10, 1, 1, 0.04f, 4);
        // Ornate Winged Crossguard
        mesh_add_bevel_box(pm, v3(0, 0.22f, 0), v3(0.32f, 0.07f, 0.09f), 0.025f, 1.0f, 0.88f, 0.45f);
        // Sharp 4-faceted diamond blade cross-section tapering to point
        LoftRing blade[5] = {
            {v3(0, 0.28f, 0), bw, 0.042f, 1.0f, 1.0f, 1.0f, 0},
            {v3(0, 0.28f + len * 0.38f, 0), bw * 0.96f, 0.038f, 1.0f, 1.0f, 1.0f, 0},
            {v3(0, 0.28f + len * 0.74f, 0), bw * 0.76f, 0.032f, 1.0f, 1.0f, 1.0f, 0},
            {v3(0, 0.28f + len * 0.93f, 0), bw * 0.34f, 0.020f, 1.0f, 1.0f, 1.0f, 0},
            {v3(0, 0.28f + len, 0), 0.01f, 0.008f, 1.0f, 1.0f, 1.0f, 0}
        };
        mesh_add_loft(pm, blade, 5, 6, 1, 1, 0.0f, 1);
    }

    f3d_add_node(&m, "weapon", root, 0, 0, 0, ms);
    f3d_save(out_path, &m);
    f3d_free(&m);
}

static void sculpt_enemy_or_boss(const char *out_path, int id, int is_boss) {
    F3dModel m;
    f3d_init(&m);
    char kd[128], ks[128], ke[128];
    if (is_boss) {
        snprintf(kd, sizeof(kd), "textures/bosses/boss_%d_d.png", id);
        snprintf(ks, sizeof(ks), "textures/bosses/boss_%d_s.png", id);
        snprintf(ke, sizeof(ke), "textures/bosses/boss_%d_e.png", id);
    } else {
        snprintf(kd, sizeof(kd), "textures/enemies/en_%d_d.png", id);
        snprintf(ks, sizeof(ks), "textures/enemies/en_%d_s.png", id);
        snprintf(ke, sizeof(ke), "textures/enemies/en_%d_e.png", id);
    }

    RGB ke_col = (is_boss && id >= 9) ? rgb(1.0f, 0.38f, 0.10f)
               : (is_boss && id <= 5 ? rgb(0.28f, 0.85f, 1.0f) : rgb(0.85f, 0.22f, 0.55f));
    int mat = f3d_add_mat(&m, "foe_mat", kd, ks, ke, rgb(1, 1, 1), rgb(0.9f, 0.9f, 1.0f), ke_col, 32.0f);
    int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);

    float sc = is_boss ? 1.85f : 1.0f;

    // Articulated Torso + Carapace + Spikes
    int mTorso = f3d_add_mesh(&m, "torso_mesh", mat);
    F3dMesh *pt = &m.meshes[mTorso];
    if (!is_boss && (id == 0 || id == 4)) {
        // Faceted crystalline Frost Slime / Ice Golem body
        mesh_add_ellipsoid(pt, v3(0, 0.95f, 0), v3(0.95f, 0.88f, 0.95f), 10, 14, 0.85f, 0.95f, 1.0f, 0.08f, 4);
        for (int s = 0; s < 5; s++) {
            float a = s * 1.25f;
            mesh_add_crystal(pt, v3(cosf(a) * 0.45f, 1.45f, sinf(a) * 0.45f), 0.85f, 0.22f, cosf(a) * 0.25f, sinf(a) * 0.25f, 0.7f, 0.95f, 1.0f);
        }
    } else {
        LoftRing body[6] = {
            {v3(0, 0.0f, 0), 0.38f * sc, 0.45f * sc, 0.75f, 0.75f, 0.8f, 0},
            {v3(0, 0.35f * sc, 0), 0.44f * sc, 0.52f * sc, 0.88f, 0.88f, 0.92f, 0},
            {v3(0, 0.75f * sc, 0), 0.56f * sc, 0.72f * sc, 1.0f, 1.0f, 1.0f, 0},
            {v3(0, 1.10f * sc, 0), 0.58f * sc, 0.74f * sc, 1.0f, 1.0f, 1.0f, 0},
            {v3(0, 1.32f * sc, 0), 0.38f * sc, 0.46f * sc, 0.92f, 0.92f, 0.95f, 0},
            {v3(0, 1.46f * sc, 0), 0.22f * sc, 0.25f * sc, 0.85f, 0.85f, 0.90f, 0}
        };
        mesh_add_loft(pt, body, 6, 14, 1, 1, is_boss ? 0.08f : 0.04f, 6);
        mesh_add_ellipsoid(pt, v3(0, 1.12f * sc, 0.76f * sc), v3(0.40f * sc, 0.30f * sc, 0.34f * sc), 8, 10, 1, 1, 1, 0.08f, 3);
        mesh_add_ellipsoid(pt, v3(0, 1.12f * sc, -0.76f * sc), v3(0.40f * sc, 0.30f * sc, 0.34f * sc), 8, 10, 1, 1, 1, 0.08f, 3);
        if (is_boss) {
            for (int k = 0; k < 4; k++) {
                float ang = (k - 1.5f) * 0.45f;
                mesh_add_crystal(pt, v3(-0.42f * sc, 1.18f * sc, ang * sc * 0.7f), 1.35f, 0.24f, -0.35f, ang * 0.35f, 1, 0.95f, 0.95f);
            }
        }
    }
    int torsoNode = f3d_add_node(&m, "torso", root, 0, 1.05f * sc, 0, mTorso);

    // Boss/Enemy Head & Crown/Horns
    int mHead = f3d_add_mesh(&m, "head_mesh", mat);
    F3dMesh *ph = &m.meshes[mHead];
    mesh_add_ellipsoid(ph, v3(0.05f * sc, 0.36f * sc, 0), v3(0.38f * sc, 0.40f * sc, 0.36f * sc), 10, 12, 1, 1, 1, 0.04f, 4);
    mesh_add_bevel_box(ph, v3(0.34f * sc, 0.36f * sc, 0.14f * sc), v3(0.08f * sc, 0.06f * sc, 0.08f * sc), 0.02f, 1, 1, 1);
    mesh_add_bevel_box(ph, v3(0.34f * sc, 0.36f * sc, -0.14f * sc), v3(0.08f * sc, 0.06f * sc, 0.08f * sc), 0.02f, 1, 1, 1);
    if (is_boss) {
        int crown_pts = 5 + (id % 3);
        for (int c = 0; c < crown_pts; c++) {
            float a = (float)c * (2.0f * (float)M_PI / crown_pts);
            mesh_add_crystal(ph, v3(cosf(a) * 0.26f * sc, 0.68f * sc, sinf(a) * 0.26f * sc),
                0.75f + (c % 2) * 0.35f, 0.14f, cosf(a) * 0.16f, sinf(a) * 0.16f, 1.0f, 0.9f, 0.6f);
        }
    } else {
        mesh_add_crystal(ph, v3(0, 0.68f * sc, 0.22f * sc), 0.46f, 0.10f, 0.10f, 0.14f, 1, 1, 1);
        mesh_add_crystal(ph, v3(0, 0.68f * sc, -0.22f * sc), 0.46f, 0.10f, 0.10f, -0.14f, 1, 1, 1);
    }
    f3d_add_node(&m, "head", torsoNode, 0, 1.46f * sc, 0, mHead);

    // Boss or Bat wings
    if (is_boss || (!is_boss && (id == 3 || id == 5))) {
        int mWL = f3d_add_mesh(&m, "wing_l_mesh", mat);
        mesh_add_wing(&m.meshes[mWL], -1.0f, is_boss ? 1.95f : 1.0f, 1.0f, 0.92f, 0.92f);
        f3d_add_node(&m, "wing_l", torsoNode, -0.35f * sc, 1.0f * sc, -0.25f * sc, mWL);

        int mWR = f3d_add_mesh(&m, "wing_r_mesh", mat);
        mesh_add_wing(&m.meshes[mWR], 1.0f, is_boss ? 1.95f : 1.0f, 1.0f, 0.92f, 0.92f);
        f3d_add_node(&m, "wing_r", torsoNode, -0.35f * sc, 1.0f * sc, 0.25f * sc, mWR);
    }

    // Articulated Claws / Arms
    for (int side = 0; side < 2; side++) {
        float sz = (side == 0 ? -0.82f : 0.82f) * sc;
        int mA = f3d_add_mesh(&m, side == 0 ? "arm_l_mesh" : "arm_r_mesh", mat);
        LoftRing ar[4] = {
            {v3(0, 0, 0), 0.20f * sc, 0.20f * sc, 0.95f, 0.95f, 1, 0},
            {v3(0.08f * sc, -0.45f * sc, 0), 0.18f * sc, 0.18f * sc, 0.9f, 0.9f, 0.95f, 0},
            {v3(0.18f * sc, -0.88f * sc, 0), 0.24f * sc, 0.22f * sc, 1, 1, 1, 0},
            {v3(0.28f * sc, -1.12f * sc, 0), 0.10f * sc, 0.10f * sc, 1, 0.9f, 0.9f, 0}
        };
        mesh_add_loft(&m.meshes[mA], ar, 4, 10, 1, 1, 0.06f, 4);
        if (is_boss && side == 1) {
            // Massive boss greatsword/claw blade
            mesh_add_crystal(&m.meshes[mA], v3(0.35f * sc, -0.95f * sc, 0), 1.85f, 0.22f, 0.95f, 0, 1.0f, 0.85f, 0.6f);
        }
        f3d_add_node(&m, side == 0 ? "arm_l" : "arm_r", torsoNode, 0, 1.12f * sc, sz, mA);
    }

    // Articulated Legs
    for (int side = 0; side < 2; side++) {
        float sz = (side == 0 ? -0.32f : 0.32f) * sc;
        int mL = f3d_add_mesh(&m, side == 0 ? "leg_l_mesh" : "leg_r_mesh", mat);
        LoftRing lr[3] = {
            {v3(0, 0, 0), 0.22f * sc, 0.22f * sc, 0.85f, 0.85f, 0.9f, 0},
            {v3(0, -0.62f * sc, 0), 0.20f * sc, 0.20f * sc, 0.9f, 0.9f, 0.95f, 0},
            {v3(0.08f * sc, -1.04f * sc, 0), 0.26f * sc, 0.22f * sc, 0.8f, 0.8f, 0.85f, 0}
        };
        mesh_add_loft(&m.meshes[mL], lr, 3, 10, 1, 1, 0, 1);
        f3d_add_node(&m, side == 0 ? "leg_l" : "leg_r", root, 0, 1.05f * sc, sz, mL);
    }

    f3d_save(out_path, &m);
    f3d_free(&m);
}

static void sculpt_environment_and_props(const char *models_dir) {
    char path[512];

    // 1. Sculpted Curved Dome Stone Medallion Floor (9x9 cushioned dome patch fitting 4x4 seamless grid!)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "floor", "textures/env/biome_0_floor_d.png", "textures/env/biome_0_floor_s.png", "",
            rgb(1, 1, 1), rgb(0.45f, 0.55f, 0.68f), rgb(0, 0, 0), 20.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "floor_mesh", mat);
        F3dMesh *pf = &m.meshes[ms];
        const int gn = 8;
        int stride = gn + 1, base = pf->vert_count;
        for (int iz = 0; iz <= gn; iz++) {
            float tz = (float)iz / (float)gn;
            float z = -2.02f + tz * 4.04f;
            float sz = sinf(tz * (float)M_PI);
            for (int ix = 0; ix <= gn; ix++) {
                float tx = (float)ix / (float)gn;
                float x = -2.02f + tx * 4.04f;
                float sx = sinf(tx * (float)M_PI);
                float h = 0.055f * sx * sz;
                float dx = -0.055f * ((float)M_PI / 4.04f) * cosf(tx * (float)M_PI) * sz;
                float dz = -0.055f * ((float)M_PI / 4.04f) * sx * cosf(tz * (float)M_PI);
                float shade = 0.88f + 0.12f * sx * sz;
                mesh_push_v(pf, v3(x, h, z), v3_norm(v3(dx, 1.0f, dz)), tx, tz, shade, shade, shade);
            }
        }
        for (int iz = 0; iz < gn; iz++) {
            for (int ix = 0; ix < gn; ix++) {
                int a = base + iz * stride + ix, b = a + 1, c = a + stride, d = c + 1;
                mesh_push_tri(pf, a, c, b);
                mesh_push_tri(pf, b, c, d);
            }
        }
        mesh_add_torus(pf, v3(0, 0.01f, 0), 1.32f, 0.045f, 20, 6, 0, 0.92f, 0.96f, 1.0f);
        f3d_add_node(&m, "slab", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/env/floor.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 2. Sculpted Curved Cylindrical Bastion Turret Wall (overlapping curved stone towers & domed parapet crown!)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "wall", "textures/env/biome_0_wall_d.png", "textures/env/biome_0_wall_s.png", "",
            rgb(1, 1, 1), rgb(0.45f, 0.55f, 0.68f), rgb(0, 0, 0), 22.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "wall_mesh", mat);
        LoftRing wr[7] = {
            {v3(0, 0.0f, 0), 2.18f, 2.18f, 0.82f, 0.84f, 0.88f, 0},
            {v3(0, 0.52f, 0), 2.02f, 2.02f, 0.92f, 0.94f, 0.96f, 0},
            {v3(0, 2.10f, 0), 1.94f, 1.94f, 1.00f, 1.00f, 1.00f, 0},
            {v3(0, 3.85f, 0), 2.00f, 2.00f, 1.00f, 1.00f, 1.00f, 0},
            {v3(0, 4.25f, 0), 2.20f, 2.20f, 1.04f, 1.04f, 1.05f, 0},
            {v3(0, 4.65f, 0), 1.72f, 1.72f, 0.96f, 0.98f, 1.00f, 0},
            {v3(0, 4.95f, 0), 0.72f, 0.72f, 0.92f, 0.94f, 0.98f, 0}
        };
        mesh_add_loft(&m.meshes[ms], wr, 7, 18, 0, 1, 0.04f, 8);
        mesh_add_torus(&m.meshes[ms], v3(0, 4.28f, 0), 2.16f, 0.14f, 20, 6, 0, 0.95f, 0.98f, 1.0f);
        mesh_add_ellipsoid(&m.meshes[ms], v3(0, 4.88f, 0), v3(1.15f, 0.58f, 1.15f), 8, 14, 0.96f, 0.98f, 1.0f, 0, 1);
        f3d_add_node(&m, "wall", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/env/wall.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 3. Sculpted Fluted Stone Temple Pillar with Rounded Plinth & Bowl Capital
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "pillar", "textures/env/biome_0_pillar_d.png", "textures/env/biome_0_pillar_s.png", "",
            rgb(1, 1, 1), rgb(0.65f, 0.72f, 0.82f), rgb(0, 0, 0), 26.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "pillar_mesh", mat);
        LoftRing shaft[7] = {
            {v3(0, 0.0f, 0), 1.52f, 1.52f, 0.86f, 0.88f, 0.92f, 0},
            {v3(0, 0.45f, 0), 1.24f, 1.24f, 0.92f, 0.94f, 0.96f, 0},
            {v3(0, 0.72f, 0), 1.02f, 1.02f, 0.96f, 0.98f, 1, 0},
            {v3(0, 2.00f, 0), 0.90f, 0.90f, 1, 1, 1, 0},
            {v3(0, 3.35f, 0), 0.96f, 0.96f, 1, 1, 1, 0},
            {v3(0, 3.75f, 0), 1.28f, 1.28f, 0.98f, 0.98f, 1, 0},
            {v3(0, 4.15f, 0), 1.54f, 1.54f, 1, 1, 1, 0}
        };
        mesh_add_loft(&m.meshes[ms], shaft, 7, 18, 1, 1, 0.08f, 10);
        mesh_add_torus(&m.meshes[ms], v3(0, 0.50f, 0), 1.25f, 0.14f, 20, 8, 0, 0.95f, 0.96f, 1);
        mesh_add_torus(&m.meshes[ms], v3(0, 3.82f, 0), 1.28f, 0.14f, 20, 8, 0, 1, 1, 1);
        f3d_add_node(&m, "pillar", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/env/pillar.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 4. Curved Ice Patch Dome & Round Trap Spike Disc
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "ice", "textures/env/biome_0_ice_d.png", "textures/env/biome_0_ice_s.png", "textures/env/biome_0_ice_e.png",
            rgb(0.85f, 0.96f, 1.0f), rgb(1, 1, 1), rgb(0.18f, 0.65f, 0.95f), 64.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "ice_mesh", mat);
        LoftRing ir[3] = {
            {v3(0, 0.0f, 0), 1.88f, 1.88f, 0.80f, 0.94f, 1.0f, 0},
            {v3(0, 0.08f, 0), 1.52f, 1.52f, 0.92f, 0.98f, 1.0f, 0.2f},
            {v3(0, 0.13f, 0), 0.75f, 0.75f, 1.0f, 1.0f, 1.0f, 0.4f}
        };
        mesh_add_loft(&m.meshes[ms], ir, 3, 18, 0, 1, 0.12f, 5);
        mesh_add_crystal(&m.meshes[ms], v3(-1.1f, 0.05f, -1.1f), 0.72f, 0.24f, 0.1f, 0.1f, 0.8f, 0.98f, 1.0f);
        mesh_add_crystal(&m.meshes[ms], v3(1.1f, 0.05f, 0.9f), 0.56f, 0.20f, -0.1f, -0.1f, 0.8f, 0.98f, 1.0f);
        f3d_add_node(&m, "ice", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/env/ice_patch.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "spike", "textures/env/spike_d.png", "textures/env/spike_s.png", "",
            rgb(0.95f, 0.95f, 1), rgb(1, 1, 1), rgb(0.45f, 0.12f, 0.12f), 50.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "spike_mesh", mat);
        LoftRing sr[3] = {
            {v3(0, 0.0f, 0), 1.82f, 1.82f, 0.45f, 0.45f, 0.50f, 0},
            {v3(0, 0.10f, 0), 1.65f, 1.65f, 0.58f, 0.58f, 0.64f, 0},
            {v3(0, 0.14f, 0), 1.15f, 1.15f, 0.52f, 0.52f, 0.58f, 0}
        };
        mesh_add_loft(&m.meshes[ms], sr, 3, 18, 0, 1, 0.04f, 8);
        float off[4][2] = {{-0.8f, -0.8f}, {0.8f, -0.8f}, {-0.8f, 0.8f}, {0.8f, 0.8f}};
        for (int i = 0; i < 4; i++) {
            mesh_add_crystal(&m.meshes[ms], v3(off[i][0], 0.12f, off[i][1]), 1.15f, 0.28f, 0, 0, 1.0f, 0.88f, 0.88f);
        }
        f3d_add_node(&m, "spikes", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/env/spike.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 5. Curved Gothic Stone Exit Portal (Fluted Columns + True Sweeping Curved Stone Arch + Spinning Vortex Torus)
    {
        F3dModel m; f3d_init(&m);
        int matArch = f3d_add_mat(&m, "arch", "textures/env/biome_0_pillar_d.png", "textures/env/biome_0_pillar_s.png", "",
            rgb(1, 1, 1), rgb(0.8f, 0.9f, 1), rgb(0.15f, 0.35f, 0.65f), 32.0f);
        int matRing = f3d_add_mat(&m, "vortex", "textures/env/portal_d.png", "textures/env/portal_s.png", "textures/env/portal_e.png",
            rgb(0.4f, 0.92f, 1), rgb(1, 1, 1), rgb(0.28f, 0.88f, 1.0f), 64.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int mArch = f3d_add_mesh(&m, "arch_mesh", matArch);
        // Round stepped stone dais + two rounded columns + sweeping semicircular arch crown!
        LoftRing dais[3] = {
            {v3(0, 0.0f, 0), 1.85f, 3.05f, 0.85f, 0.9f, 1, 0},
            {v3(0, 0.32f, 0), 1.65f, 2.85f, 0.95f, 0.98f, 1, 0},
            {v3(0, 0.42f, 0), 1.45f, 2.65f, 1, 1, 1, 0}
        };
        mesh_add_loft(&m.meshes[mArch], dais, 3, 20, 0, 1, 0, 1);
        for (int s = -1; s <= 1; s += 2) {
            LoftRing col[4] = {
                {v3(0, 0.40f, s * 2.1f), 0.62f, 0.62f, 0.9f, 0.94f, 1, 0},
                {v3(0, 1.50f, s * 2.1f), 0.48f, 0.48f, 0.98f, 0.98f, 1, 0},
                {v3(0, 2.65f, s * 2.1f), 0.52f, 0.52f, 1, 1, 1, 0},
                {v3(0, 2.95f, s * 2.1f), 0.64f, 0.64f, 1, 1, 1, 0}
            };
            mesh_add_loft(&m.meshes[mArch], col, 4, 14, 1, 1, 0.05f, 6);
        }
        mesh_add_curved_arch(&m.meshes[mArch], v3(0, 2.85f, 0), 2.10f, 2.15f, 0.58f, 0.48f, 16, 0.96f, 0.98f, 1.0f);
        mesh_add_crystal(&m.meshes[mArch], v3(0, 5.25f, 0), 1.10f, 0.32f, 0, 0, 0.45f, 0.92f, 1.0f);
        f3d_add_node(&m, "arch", root, 0, 0, 0, mArch);

        int mRing = f3d_add_mesh(&m, "ring_mesh", matRing);
        mesh_add_torus(&m.meshes[mRing], v3(0, 0, 0), 1.65f, 0.16f, 24, 10, 1, 0.5f, 0.95f, 1.0f);
        f3d_add_node(&m, "portal_ring", root, 0, 2.6f, 0, mRing);

        snprintf(path, sizeof(path), "%s/env/portal.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 6. Barrel-Vaulted Treasure Chest & Circular Altar Shrine & Blue Gem
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "chest", "textures/props/chest_d.png", "textures/props/chest_s.png", "textures/props/chest_e.png",
            rgb(1, 1, 1), rgb(1, 0.9f, 0.55f), rgb(0.45f, 0.35f, 0.08f), 40.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int mBase = f3d_add_mesh(&m, "base_mesh", mat);
        LoftRing cb[4] = {
            {v3(0, 0.0f, 0), 0.92f, 1.24f, 0.85f, 0.78f, 0.65f, 0},
            {v3(0, 0.48f, 0), 0.86f, 1.18f, 0.95f, 0.88f, 0.72f, 0},
            {v3(0, 0.92f, 0), 0.90f, 1.22f, 1.0f, 0.92f, 0.75f, 0},
            {v3(0, 1.00f, 0), 0.84f, 1.16f, 0.95f, 0.88f, 0.72f, 0}
        };
        mesh_add_loft(&m.meshes[mBase], cb, 4, 12, 1, 1, 0.02f, 4);
        mesh_add_ellipsoid(&m.meshes[mBase], v3(0.88f, 0.85f, 0), v3(0.10f, 0.18f, 0.14f), 6, 8, 1.0f, 0.92f, 0.35f, 0, 1);
        f3d_add_node(&m, "base", root, 0, 0, 0, mBase);

        int mLid = f3d_add_mesh(&m, "lid_mesh", mat);
        // Semicircular barrel-vault arch lid rotating around Z hinge!
        mesh_add_ellipsoid(&m.meshes[mLid], v3(0.45f, 0.05f, 0), v3(0.88f, 0.54f, 1.18f), 8, 14, 1.0f, 0.92f, 0.72f, 0, 1);
        mesh_add_torus(&m.meshes[mLid], v3(0.45f, 0.06f, 0.65f), 0.64f, 0.06f, 16, 6, 1, 1.0f, 0.90f, 0.45f);
        mesh_add_torus(&m.meshes[mLid], v3(0.45f, 0.06f, -0.65f), 0.64f, 0.06f, 16, 6, 1, 1.0f, 0.90f, 0.45f);
        f3d_add_node(&m, "lid", root, -0.45f, 0.98f, 0, mLid);
        snprintf(path, sizeof(path), "%s/props/chest.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "shrine", "textures/props/shrine_d.png", "textures/props/shrine_s.png", "textures/props/shrine_e.png",
            rgb(1, 1, 1), rgb(0.85f, 0.95f, 1), rgb(0.25f, 0.85f, 1), 48.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int mBase = f3d_add_mesh(&m, "base_mesh", mat);
        LoftRing sb[5] = {
            {v3(0, 0.0f, 0), 1.48f, 1.48f, 0.82f, 0.88f, 0.95f, 0},
            {v3(0, 0.48f, 0), 1.28f, 1.28f, 0.92f, 0.95f, 1.0f, 0},
            {v3(0, 0.68f, 0), 0.88f, 0.88f, 0.95f, 0.96f, 1.0f, 0},
            {v3(0, 1.38f, 0), 0.72f, 0.72f, 1.0f, 1.0f, 1.0f, 0},
            {v3(0, 1.56f, 0), 0.92f, 0.92f, 1.0f, 1.0f, 1.0f, 0}
        };
        mesh_add_loft(&m.meshes[mBase], sb, 5, 16, 1, 1, 0.03f, 8);
        mesh_add_torus(&m.meshes[mBase], v3(0, 0.52f, 0), 1.28f, 0.09f, 18, 6, 0, 0.55f, 0.92f, 1.0f);
        f3d_add_node(&m, "pedestal", root, 0, 0, 0, mBase);
        int mCry = f3d_add_mesh(&m, "crystal_mesh", mat);
        mesh_add_crystal(&m.meshes[mCry], v3(0, -0.55f, 0), 1.45f, 0.44f, 0, 0, 0.6f, 0.96f, 1.0f);
        mesh_add_torus(&m.meshes[mCry], v3(0, 0.12f, 0), 0.72f, 0.06f, 18, 6, 0, 0.85f, 0.95f, 1.0f);
        f3d_add_node(&m, "crystal", root, 0, 2.35f, 0, mCry);
        snprintf(path, sizeof(path), "%s/props/shrine.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "gem", "textures/props/blue_gem_d.png", "textures/props/blue_gem_s.png", "textures/props/blue_gem_e.png",
            rgb(0.45f, 0.92f, 1), rgb(1, 1, 1), rgb(0.22f, 0.82f, 1), 72.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "gem_mesh", mat);
        mesh_add_crystal(&m.meshes[ms], v3(0, -0.1f, 0), 1.05f, 0.56f, 0, 0, 0.5f, 0.95f, 1.0f);
        mesh_add_crystal(&m.meshes[ms], v3(0, -0.1f, 0), -0.82f, 0.56f, 0, 0, 0.35f, 0.82f, 0.98f);
        f3d_add_node(&m, "gem", root, 0, 0.9f, 0, ms);
        snprintf(path, sizeof(path), "%s/props/blue_gem.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 7. 6 Gear Pickup Models (Helm, Chest, Legs, Boots, Trinket, Cog)
    for (int g = 0; g < 6; g++) {
        F3dModel m; f3d_init(&m);
        char kd[128], ks[128];
        snprintf(kd, sizeof(kd), "textures/gear/gear_%d_d.png", g);
        snprintf(ks, sizeof(ks), "textures/gear/gear_%d_s.png", g);
        int mat = f3d_add_mat(&m, "gear", kd, ks, "", rgb(1, 1, 1), rgb(1, 1, 0.95f), rgb(0.25f, 0.45f, 0.65f), 45.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "gear_mesh", mat);
        F3dMesh *pm = &m.meshes[ms];
        if (g == 0) {
            mesh_add_ellipsoid(pm, v3(0, 0.72f, 0), v3(0.55f, 0.58f, 0.52f), 10, 12, 1, 1, 1, 0.04f, 4);
            mesh_add_curved_plate(pm, v3(0.05f, 0.65f, 0), 0.52f, 0.48f, 0.22f, 0.0f, 2.0f, 0.06f, 8, 0.3f, 0.85f, 1.0f);
        } else if (g == 1) {
            mesh_add_curved_plate(pm, v3(0, 0.78f, 0), 0.44f, 0.62f, 0.95f, 0.0f, 3.8f, 0.09f, 12, 1, 1, 1);
            mesh_add_ellipsoid(pm, v3(0, 1.18f, 0.68f), v3(0.32f, 0.25f, 0.30f), 6, 10, 1, 0.92f, 0.8f, 0, 1);
            mesh_add_ellipsoid(pm, v3(0, 1.18f, -0.68f), v3(0.32f, 0.25f, 0.30f), 6, 10, 1, 0.92f, 0.8f, 0, 1);
        } else if (g == 2) {
            LoftRing grL[3] = {{v3(0, 0.2f, 0.25f), 0.24f, 0.24f, 1, 1, 1, 0}, {v3(0, 0.75f, 0.25f), 0.26f, 0.26f, 1, 1, 1, 0}, {v3(0, 1.25f, 0.25f), 0.28f, 0.28f, 1, 1, 1, 0}};
            LoftRing grR[3] = {{v3(0, 0.2f, -0.25f), 0.24f, 0.24f, 1, 1, 1, 0}, {v3(0, 0.75f, -0.25f), 0.26f, 0.26f, 1, 1, 1, 0}, {v3(0, 1.25f, -0.25f), 0.28f, 0.28f, 1, 1, 1, 0}};
            mesh_add_loft(pm, grL, 3, 12, 1, 1, 0, 1);
            mesh_add_loft(pm, grR, 3, 12, 1, 1, 0, 1);
        } else if (g == 3) {
            mesh_add_ellipsoid(pm, v3(0.08f, 0.45f, 0.28f), v3(0.34f, 0.32f, 0.22f), 8, 10, 1, 1, 1, 0.04f, 3);
            mesh_add_ellipsoid(pm, v3(0.08f, 0.45f, -0.28f), v3(0.34f, 0.32f, 0.22f), 8, 10, 1, 1, 1, 0.04f, 3);
        } else if (g == 4) {
            mesh_add_torus(pm, v3(0, 0.85f, 0), 0.46f, 0.08f, 18, 8, 1, 1, 0.9f, 0.5f);
            mesh_add_crystal(pm, v3(0, 0.45f, 0), 0.75f, 0.28f, 0, 0, 0.45f, 0.95f, 1.0f);
        } else {
            mesh_add_torus(pm, v3(0, 0.85f, 0), 0.55f, 0.14f, 16, 8, 1, 0.95f, 0.85f, 0.55f);
            for (int t = 0; t < 8; t++) {
                float a = t * (float)M_PI * 0.25f;
                mesh_add_bevel_box(pm, v3(0, 0.85f + cosf(a) * 0.68f, sinf(a) * 0.68f), v3(0.14f, 0.14f, 0.14f), 0.02f, 1, 0.9f, 0.6f);
            }
        }
        f3d_add_node(&m, "gear", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/gear/gear_%d.f3d", models_dir, g);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 8. 6 Companion Pets + 3D Projectiles & Pedestal
    for (int p = 0; p < 6; p++) {
        F3dModel m; f3d_init(&m);
        char kd[128], ke[128];
        snprintf(kd, sizeof(kd), "textures/pets/pet_%d_d.png", p);
        snprintf(ke, sizeof(ke), "textures/pets/pet_%d_e.png", p);
        int mat = f3d_add_mat(&m, "pet", kd, kd, ke, rgb(1, 1, 1), rgb(1, 1, 1), rgb(0.45f, 0.85f, 1.0f), 40.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "pet_mesh", mat);
        mesh_add_ellipsoid(&m.meshes[ms], v3(0, 0, 0), v3(0.55f, 0.48f, 0.48f), 10, 12, 1, 1, 1, 0.05f, 3);
        mesh_add_wing(&m.meshes[ms], -1.0f, 0.72f, 1, 1, 1);
        mesh_add_wing(&m.meshes[ms], 1.0f, 0.72f, 1, 1, 1);
        f3d_add_node(&m, "pet", root, 0, 0.6f, 0, ms);
        snprintf(path, sizeof(path), "%s/pets/pet_%d.f3d", models_dir, p);
        f3d_save(path, &m); f3d_free(&m);
    }

    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "proj", "textures/env/portal_d.png", "textures/env/portal_s.png", "textures/env/portal_e.png",
            rgb(0.45f, 0.95f, 1), rgb(1, 1, 1), rgb(0.4f, 0.92f, 1), 64.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "proj_mesh", mat);
        mesh_add_crystal(&m.meshes[ms], v3(0, -0.45f, 0), 1.15f, 0.32f, 0, 0, 0.8f, 0.98f, 1.0f);
        f3d_add_node(&m, "bolt", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/props/ice_lance.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 9. Stylized 3D Hero Pedestal for Main Menu & Loot Beams
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "pedestal", "textures/env/biome_0_pillar_d.png", "textures/env/biome_0_pillar_s.png", "textures/env/portal_e.png",
            rgb(0.85f, 0.92f, 1), rgb(0.95f, 0.98f, 1), rgb(0.18f, 0.65f, 0.95f), 42.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "ped_mesh", mat);
        LoftRing pr[4] = {
            {v3(0, -0.45f, 0), 2.35f, 2.35f, 0.68f, 0.72f, 0.80f, 0},
            {v3(0, -0.18f, 0), 2.05f, 2.05f, 0.86f, 0.90f, 0.96f, 0},
            {v3(0, -0.02f, 0), 1.85f, 1.85f, 1.0f, 1.0f, 1.0f, 0},
            {v3(0, 0.0f, 0), 1.78f, 1.78f, 0.92f, 0.96f, 1.0f, 0}
        };
        mesh_add_loft(&m.meshes[ms], pr, 4, 24, 1, 1, 0.03f, 8);
        mesh_add_torus(&m.meshes[ms], v3(0, -0.02f, 0), 1.88f, 0.06f, 24, 6, 0, 0.35f, 0.88f, 1.0f);
        f3d_add_node(&m, "pedestal", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/props/pedestal.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 10. Tiered Healing Fountain + Blacksmith Forge + Dungeon Brazier + 3D AoE Ring
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fountain", "textures/props/shrine_d.png", "textures/props/shrine_s.png", "textures/props/shrine_e.png",
            rgb(0.9f, 1.0f, 0.96f), rgb(1, 1, 1), rgb(0.18f, 0.92f, 0.72f), 52.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "fountain_mesh", mat);
        LoftRing br[5] = {
            {v3(0, 0, 0), 1.65f, 1.65f, 0.78f, 0.85f, 0.9f, 0},
            {v3(0, 0.45f, 0), 1.85f, 1.85f, 0.95f, 1, 1, 0},
            {v3(0, 0.72f, 0), 1.70f, 1.70f, 1, 1, 1, 0},
            {v3(0, 0.85f, 0), 0.55f, 0.55f, 0.85f, 0.98f, 0.92f, 0},
            {v3(0, 1.85f, 0), 0.42f, 0.42f, 0.92f, 1, 0.98f, 0}
        };
        mesh_add_loft(&m.meshes[ms], br, 5, 20, 1, 1, 0.04f, 8);
        mesh_add_crystal(&m.meshes[ms], v3(0, 1.85f, 0), 0.95f, 0.34f, 0, 0, 0.35f, 1.0f, 0.78f);
        f3d_add_node(&m, "fountain", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/props/fountain.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "forge", "textures/props/chest_d.png", "textures/props/chest_s.png", "textures/props/chest_e.png",
            rgb(1, 0.92f, 0.85f), rgb(1, 0.9f, 0.7f), rgb(1.0f, 0.42f, 0.12f), 44.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "forge_mesh", mat);
        // Curved Domed Brick Hearth & Hood + Curved Blacksmith Anvil
        LoftRing kiln[5] = {
            {v3(-0.75f, 0.0f, 0), 0.95f, 1.25f, 0.72f, 0.68f, 0.68f, 0},
            {v3(-0.75f, 0.95f, 0), 0.90f, 1.18f, 0.76f, 0.72f, 0.70f, 0},
            {v3(-0.75f, 1.65f, 0), 0.75f, 0.95f, 0.72f, 0.70f, 0.72f, 0},
            {v3(-0.75f, 2.55f, 0), 0.52f, 0.58f, 0.68f, 0.68f, 0.72f, 0},
            {v3(-0.75f, 3.05f, 0), 0.38f, 0.40f, 0.65f, 0.66f, 0.70f, 0}
        };
        mesh_add_loft(&m.meshes[ms], kiln, 5, 16, 1, 1, 0, 1);
        mesh_add_curved_arch(&m.meshes[ms], v3(-0.25f, 0.65f, 0), 0.62f, 0.68f, 0.26f, 0.16f, 12, 0.9f, 0.6f, 0.45f);
        mesh_add_crystal(&m.meshes[ms], v3(-0.28f, 1.15f, 0), 0.65f, 0.32f, 0.15f, 0, 1.0f, 0.58f, 0.15f);
        LoftRing anvil[4] = {
            {v3(0.75f, 0.0f, 0), 0.58f, 0.52f, 0.55f, 0.58f, 0.62f, 0},
            {v3(0.75f, 0.52f, 0), 0.38f, 0.36f, 0.62f, 0.66f, 0.72f, 0},
            {v3(0.75f, 0.78f, 0), 0.72f, 0.36f, 0.82f, 0.85f, 0.90f, 0},
            {v3(0.75f, 1.05f, 0), 0.78f, 0.38f, 0.88f, 0.90f, 0.95f, 0}
        };
        mesh_add_loft(&m.meshes[ms], anvil, 4, 14, 1, 1, 0, 1);
        mesh_add_crystal(&m.meshes[ms], v3(1.18f, 0.92f, 0), 0.05f, 0.26f, 0.68f, 0, 0.88f, 0.92f, 0.96f);
        f3d_add_node(&m, "forge", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/props/forge.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "brazier", "textures/env/spike_d.png", "textures/env/spike_s.png", "textures/env/portal_e.png",
            rgb(0.9f, 0.92f, 1), rgb(1, 0.95f, 0.85f), rgb(1.0f, 0.55f, 0.18f), 48.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "brazier_mesh", mat);
        LoftRing bz[4] = {
            {v3(0, 0, 0), 0.52f, 0.52f, 0.55f, 0.55f, 0.6f, 0},
            {v3(0, 0.72f, 0), 0.24f, 0.24f, 0.65f, 0.65f, 0.7f, 0},
            {v3(0, 1.05f, 0), 0.65f, 0.65f, 0.82f, 0.78f, 0.72f, 0},
            {v3(0, 1.25f, 0), 0.58f, 0.58f, 0.75f, 0.72f, 0.68f, 0}
        };
        mesh_add_loft(&m.meshes[ms], bz, 4, 12, 1, 1, 0.06f, 6);
        mesh_add_crystal(&m.meshes[ms], v3(0, 1.15f, 0), 0.72f, 0.28f, 0, 0, 1.0f, 0.72f, 0.28f);
        f3d_add_node(&m, "brazier", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/props/brazier.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "ring", "textures/env/portal_d.png", "", "textures/env/portal_e.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(0.95f, 0.95f, 1.0f), 16.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "ring_mesh", mat);
        mesh_add_torus(&m.meshes[ms], v3(0, 0.08f, 0), 1.0f, 0.055f, 32, 6, 0, 1, 1, 1);
        f3d_add_node(&m, "ring", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/props/aoe_ring.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 11. Full-3D Inverted Sky Dome (looks vivid from ANY 360-degree camera yaw/pitch!)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "sky", "textures/env/sky_0.png", "", "textures/env/sky_0.png",
            rgb(1, 1, 1), rgb(0, 0, 0), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "sky_mesh", mat);
        F3dMesh *ps = &m.meshes[ms];
        const int stacks = 16, slices = 32;
        const float R = 135.0f;
        int base = ps->vert_count, stride = slices + 1;
        for (int st = 0; st <= stacks; st++) {
            float v = (float)st / (float)stacks;
            float phi = v * (float)M_PI;
            float sp = sinf(phi), cp = cosf(phi);
            for (int sl = 0; sl <= slices; sl++) {
                float u = (float)sl / (float)slices;
                float th = u * 2.0f * (float)M_PI;
                Vec3 p = v3(R * sp * cosf(th), R * cp, R * sp * sinf(th));
                // Inward normals so inside of dome illuminates cleanly
                Vec3 n = v3(-sp * cosf(th), -cp, -sp * sinf(th));
                mesh_push_v(ps, p, n, u, v, 1.0f, 1.0f, 1.0f);
            }
        }
        for (int st = 0; st < stacks; st++) {
            for (int sl = 0; sl < slices; sl++) {
                int a = base + st * stride + sl, b = a + 1;
                int c = base + (st + 1) * stride + sl, d = c + 1;
                // Reversed winding for inside-facing sphere
                mesh_push_tri(ps, a, c, b);
                mesh_push_tri(ps, b, c, d);
            }
        }
        f3d_add_node(&m, "sky", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/env/skydome.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 12. 6 Crazy Volumetric 3D Skill & Ultimate VFX Meshes!
    // 12a. slash_crescent.f3d (curved 160-deg sweeping 3D energy blade arc)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fx", "textures/vfx/vfx3d_0.png", "", "textures/vfx/vfx3d_0.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "crescent_mesh", mat);
        F3dMesh *pm = &m.meshes[ms];
        const int segs = 24;
        for (int i = 0; i < segs; i++) {
            float t0 = (float)i / segs, t1 = (float)(i + 1) / segs;
            float a0 = (t0 - 0.5f) * 2.75f, a1 = (t1 - 0.5f) * 2.75f;
            float rIn0 = 1.45f + 0.55f * (1.0f - sinf(t0 * (float)M_PI));
            float rOut0 = 2.65f, rIn1 = 1.45f + 0.55f * (1.0f - sinf(t1 * (float)M_PI)), rOut1 = 2.65f;
            float th0 = 0.24f * sinf(t0 * (float)M_PI), th1 = 0.24f * sinf(t1 * (float)M_PI);
            Vec3 p0i = v3(cosf(a0) * rIn0, 0.0f, sinf(a0) * rIn0);
            Vec3 p0o = v3(cosf(a0) * rOut0, 0.0f, sinf(a0) * rOut0);
            Vec3 p1i = v3(cosf(a1) * rIn1, 0.0f, sinf(a1) * rIn1);
            Vec3 p1o = v3(cosf(a1) * rOut1, 0.0f, sinf(a1) * rOut1);
            Vec3 p0m = v3(cosf(a0) * 2.10f, th0, sinf(a0) * 2.10f);
            Vec3 p1m = v3(cosf(a1) * 2.10f, th1, sinf(a1) * 2.10f);
            mesh_add_flat_quad(pm, p0i, p0m, p1m, p1i, t0, 0, t1, 0.5f, 1, 1, 1);
            mesh_add_flat_quad(pm, p0m, p0o, p1o, p1m, t0, 0.5f, t1, 1.0f, 1, 1, 1);
        }
        f3d_add_node(&m, "vfx", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/vfx/slash_crescent.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 12b. vortex_spiral.f3d (spiraling 3D whirlwind / blizzard funnel)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fx", "textures/vfx/vfx3d_0.png", "", "textures/vfx/vfx3d_0.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "vortex_mesh", mat);
        LoftRing vr[7];
        for (int i = 0; i < 7; i++) {
            float t = i / 6.0f;
            float rad = 0.75f + t * 2.45f;
            vr[i] = (LoftRing){v3(0, t * 4.4f, 0), rad, rad, 1, 1, 1, t * 4.5f};
        }
        mesh_add_loft(&m.meshes[ms], vr, 7, 16, 0, 0, 0.34f, 4);
        f3d_add_node(&m, "vfx", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/vfx/vortex_spiral.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 12c. ice_eruption.f3d (7 towering jagged upward-bursting crystal spires!)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fx", "textures/vfx/vfx3d_0.png", "", "textures/vfx/vfx3d_0.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "eruption_mesh", mat);
        mesh_add_crystal(&m.meshes[ms], v3(0, 0, 0), 3.6f, 0.72f, 0, 0, 1, 1, 1);
        for (int s = 0; s < 6; s++) {
            float a = s * (float)M_PI / 3.0f;
            mesh_add_crystal(&m.meshes[ms], v3(cosf(a) * 1.15f, 0, sinf(a) * 1.15f),
                2.5f + (s % 2) * 0.55f, 0.48f, cosf(a) * 0.65f, sinf(a) * 0.65f, 0.9f, 0.98f, 1.0f);
        }
        f3d_add_node(&m, "vfx", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/vfx/ice_eruption.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 12d. fire_pillar.f3d (blazing flame spire + volcanic crater crown)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fx", "textures/vfx/vfx3d_1.png", "", "textures/vfx/vfx3d_1.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "pillar_mesh", mat);
        LoftRing fp[6] = {
            {v3(0, 0.0f, 0), 1.65f, 1.65f, 1, 1, 1, 0},
            {v3(0, 1.1f, 0), 1.15f, 1.15f, 1, 1, 1, 1.2f},
            {v3(0, 2.3f, 0), 1.45f, 1.45f, 1, 1, 1, 2.4f},
            {v3(0, 3.6f, 0), 1.05f, 1.05f, 1, 1, 1, 3.6f},
            {v3(0, 4.8f, 0), 0.55f, 0.55f, 1, 1, 1, 4.8f},
            {v3(0, 5.6f, 0), 0.12f, 0.12f, 1, 1, 1, 5.5f}
        };
        mesh_add_loft(&m.meshes[ms], fp, 6, 14, 1, 1, 0.28f, 5);
        mesh_add_torus(&m.meshes[ms], v3(0, 0.25f, 0), 1.85f, 0.22f, 20, 6, 0, 1, 0.8f, 0.4f);
        f3d_add_node(&m, "vfx", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/vfx/fire_pillar.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 12e. dome_burst.f3d (geodesic nova sphere)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fx", "textures/vfx/vfx3d_0.png", "", "textures/vfx/vfx3d_0.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "dome_mesh", mat);
        mesh_add_ellipsoid(&m.meshes[ms], v3(0, 0, 0), v3(1.0f, 1.0f, 1.0f), 12, 18, 1, 1, 1, 0.08f, 6);
        f3d_add_node(&m, "vfx", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/vfx/dome_burst.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 12f. meteor_core.f3d (jagged glowing meteor / comet)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fx", "textures/vfx/vfx3d_1.png", "", "textures/vfx/vfx3d_1.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "meteor_mesh", mat);
        mesh_add_ellipsoid(&m.meshes[ms], v3(0, 0, 0), v3(1.2f, 1.35f, 1.2f), 8, 12, 1, 1, 1, 0.24f, 5);
        for (int s = 0; s < 5; s++) {
            float a = s * 1.25f;
            mesh_add_crystal(&m.meshes[ms], v3(cosf(a) * 0.45f, 0.55f, sinf(a) * 0.45f), 2.1f, 0.36f, -cosf(a) * 0.25f, -sinf(a) * 0.25f, 1, 0.9f, 0.6f);
        }
        f3d_add_node(&m, "vfx", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/vfx/meteor_core.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 12g. sanguine_claw.f3d (3 sweeping parallel curved demon claw/scythe arcs inspired by Sanguine Art!)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fx", "textures/vfx/vfx3d_3.png", "", "textures/vfx/vfx3d_3.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "claw_mesh", mat);
        F3dMesh *pm = &m.meshes[ms];
        const int segs = 26;
        for (int blade = -1; blade <= 1; blade++) {
            float yOff = blade * 0.52f;
            float rBase = 1.65f + (blade == 0 ? 0.38f : 0.0f);
            float tiltZ = blade * 0.24f;
            for (int i = 0; i < segs; i++) {
                float t0 = (float)i / segs, t1 = (float)(i + 1) / segs;
                float a0 = (t0 - 0.5f) * 2.55f, a1 = (t1 - 0.5f) * 2.55f;
                float w0 = 0.72f * sinf(t0 * (float)M_PI), w1 = 0.72f * sinf(t1 * (float)M_PI);
                float h0 = 0.26f * sinf(t0 * (float)M_PI), h1 = 0.26f * sinf(t1 * (float)M_PI);
                Vec3 p0i = v3(cosf(a0) * rBase, yOff + sinf(a0) * tiltZ, sinf(a0) * rBase);
                Vec3 p0o = v3(cosf(a0) * (rBase + w0), yOff + h0 + sinf(a0) * tiltZ, sinf(a0) * (rBase + w0));
                Vec3 p1i = v3(cosf(a1) * rBase, yOff + sinf(a1) * tiltZ, sinf(a1) * rBase);
                Vec3 p1o = v3(cosf(a1) * (rBase + w1), yOff + h1 + sinf(a1) * tiltZ, sinf(a1) * (rBase + w1));
                Vec3 p0m = v3(cosf(a0) * (rBase + w0 * 0.55f), yOff + h0 * 1.4f + sinf(a0) * tiltZ, sinf(a0) * (rBase + w0 * 0.55f));
                Vec3 p1m = v3(cosf(a1) * (rBase + w1 * 0.55f), yOff + h1 * 1.4f + sinf(a1) * tiltZ, sinf(a1) * (rBase + w1 * 0.55f));
                mesh_add_flat_quad(pm, p0i, p0m, p1m, p1i, t0, 0, t1, 0.5f, 1, 1, 1);
                mesh_add_flat_quad(pm, p0m, p0o, p1o, p1m, t0, 0.5f, t1, 1.0f, 1, 1, 1);
            }
        }
        f3d_add_node(&m, "vfx", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/vfx/sanguine_claw.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 12h. sanguine_tendril.f3d (helical blood siphon whip + orbiting blood orb core!)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fx", "textures/vfx/vfx3d_3.png", "", "textures/vfx/vfx3d_3.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "tendril_mesh", mat);
        F3dMesh *pm = &m.meshes[ms];
        mesh_add_ellipsoid(pm, v3(2.8f, 0, 0), v3(0.68f, 0.68f, 0.68f), 10, 14, 1, 0.45f, 0.55f, 0.18f, 5);
        for (int arm = 0; arm < 2; arm++) {
            float phase = arm * (float)M_PI;
            LoftRing tr[8];
            for (int i = 0; i < 8; i++) {
                float t = i / 7.0f;
                float rHelix = 0.55f * sinf(t * (float)M_PI);
                float a = t * 8.0f + phase;
                tr[i] = (LoftRing){
                    v3(cosf(a) * rHelix, t * 4.5f, sinf(a) * rHelix),
                    0.34f * (1.15f - t * 0.7f), 0.34f * (1.15f - t * 0.7f),
                    1.0f, 0.35f + 0.4f * (1.0f - t), 0.45f, a
                };
            }
            // Rotate tendril horizontally along +X via vertices!
            int startV = pm->vert_count;
            mesh_add_loft(pm, tr, 8, 10, 1, 1, 0.12f, 3);
            for (int v = startV; v < pm->vert_count; v++) {
                float *vp = pm->verts + v * 12;
                float oy = vp[1], ox = vp[0];
                vp[0] = oy; // length forward along +X!
                vp[1] = ox;
            }
        }
        f3d_add_node(&m, "vfx", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/vfx/sanguine_tendril.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }

    // 12i. ring_shockwave.f3d (wide supersonic bevel shockwave crown for slams/explosions!)
    {
        F3dModel m; f3d_init(&m);
        int mat = f3d_add_mat(&m, "fx", "textures/vfx/vfx3d_0.png", "", "textures/vfx/vfx3d_0.png",
            rgb(1, 1, 1), rgb(1, 1, 1), rgb(1, 1, 1), 1.0f);
        int root = f3d_add_node(&m, "root", -1, 0, 0, 0, -1);
        int ms = f3d_add_mesh(&m, "shock_mesh", mat);
        LoftRing sw[4] = {
            {v3(0, 0.02f, 0), 1.25f, 1.25f, 1, 1, 1, 0},
            {v3(0, 0.42f, 0), 1.95f, 1.95f, 1, 1, 1, 0.4f},
            {v3(0, 0.95f, 0), 2.35f, 2.35f, 1, 1, 1, 0.8f},
            {v3(0, 1.35f, 0), 2.55f, 2.55f, 1, 1, 1, 1.2f}
        };
        mesh_add_loft(&m.meshes[ms], sw, 4, 24, 0, 0, 0.14f, 10);
        mesh_add_torus(&m.meshes[ms], v3(0, 0.18f, 0), 2.15f, 0.18f, 28, 8, 0, 1, 1, 1);
        f3d_add_node(&m, "vfx", root, 0, 0, 0, ms);
        snprintf(path, sizeof(path), "%s/vfx/ring_shockwave.f3d", models_dir);
        f3d_save(path, &m); f3d_free(&m);
    }
}

#endif
