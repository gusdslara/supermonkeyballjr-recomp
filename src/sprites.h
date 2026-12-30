#pragma once
#include <stdbool.h>
#include <stdint.h>

#define SPR_W 240
#define SPR_H 160

// Picks the output layer for one sprite (screen bbox in GBA px). Return <0 to drop it.
typedef int (*SpriteClassifyFn)(int x, int y, int w, int h, bool affine, int palette);

// Video memory of the running game. `palette` is the OBJ half (256 colors).
struct SpriteMemory {
	uint16_t dispcnt;
	const uint8_t* vram;
	const uint16_t* palette;
	const uint16_t* oam;
};

// Renders all visible OBJs into `layers[classify(...)]`
// (RGBA8888 bytes R,G,B,A; alpha 0 = empty). All `nLayers` layers are cleared first.
void sprites_decode(const struct SpriteMemory* mem, SpriteClassifyFn classify, uint32_t* const* layers, int nLayers);
