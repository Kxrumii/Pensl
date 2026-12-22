// Node bawaan Tahap 1: Gain, Pan, Mix, Delay. Info parameter dipakai registry dan node itu sendiri.
#pragma once

#include <memory>

#include "../node.h"
#include "../node_registry.h"

namespace engine {

const NodeInfo& gainInfo();
const NodeInfo& panInfo();
const NodeInfo& mixInfo();
const NodeInfo& delayInfo();

std::unique_ptr<Node> makeGain();
std::unique_ptr<Node> makePan();
std::unique_ptr<Node> makeMix();
std::unique_ptr<Node> makeDelay();

}  // namespace engine
