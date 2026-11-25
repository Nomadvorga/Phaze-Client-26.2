"""Import bounded asynchronous pack preview algorithms into Minecraft 26.2."""
from pathlib import Path
import os
import sys

root = Path(__file__).resolve().parents[1]
source = (Path(sys.argv[1]) if len(sys.argv) > 1 else root.parent / "Phaze Client") / "src/main/java/vorga/phazeclient/implement/features/modules/other"
target = root / "src/main/java/vorga/phazeclient/gui26/packs"
target.mkdir(parents=True, exist_ok=True)
replacements = {
    "package vorga.phazeclient.implement.features.modules.other;": "package vorga.phazeclient.gui26.packs;",
    "net.minecraft.client.MinecraftClient": "net.minecraft.client.Minecraft",
    "net.minecraft.client.texture.NativeImageBackedTexture": "net.minecraft.client.renderer.texture.DynamicTexture",
    "net.minecraft.client.texture.NativeImage": "com.mojang.blaze3d.platform.NativeImage",
    "net.minecraft.resource.DefaultResourcePack": "net.minecraft.server.packs.VanillaPackResources",
    "net.minecraft.resource.InputSupplier": "net.minecraft.server.packs.resources.IoSupplier",
    "net.minecraft.resource.ResourcePackProfile": "net.minecraft.server.packs.repository.Pack",
    "net.minecraft.resource.ResourcePack": "net.minecraft.server.packs.PackResources",
    "net.minecraft.resource.ResourceType": "net.minecraft.server.packs.PackType",
    "net.minecraft.util.Identifier": "net.minecraft.resources.Identifier",
    "MinecraftClient": "Minecraft", "NativeImageBackedTexture": "DynamicTexture",
    "DefaultResourcePack": "VanillaPackResources", "ResourcePackProfile": "Pack",
    "ResourcePack.ResultConsumer": "PackResources.ResourceOutput",
    "ResourcePack ": "PackResources ", "ResourceType": "PackType", "InputSupplier": "IoSupplier",
    "client.getResourcePackManager().getProfile(packId)": "client.getResourcePackRepository().getPack(packId)",
    "client.getDefaultResourcePack()": "client.getVanillaPackResources()",
    "profile.createResourcePack()": "profile.open()",
    "new DynamicTexture(image)": 'new DynamicTexture(() -> "Phaze pack preview", image)',
    ".registerTexture(": ".register(", ".destroyTexture(": ".release(",
    ".findResources(": ".listResources(", "pack.open(TYPE,": "pack.getResource(TYPE,", "source.open(TYPE,": "source.getResource(TYPE,",
    "Identifier.ofVanilla(": "Identifier.withDefaultNamespace(",
    "Identifier.of(key)": "Identifier.parse(key)", "Identifier.of(": "Identifier.fromNamespaceAndPath(",
    ".copyPixelsArgb()": ".getPixels()", ".getColorArgb(": ".getPixel(", ".setColorArgb(": ".setPixel(",
}
for name in ["PackPreviewAssets", "PackPreviewAssetLogic", "PackPreviewCache"]:
    text = (source / (name + ".java")).read_text(encoding="utf-8")
    for old, new in replacements.items():
        text = text.replace(old, new)
    destination = target / (name + ".java")
    temporary = destination.with_suffix(".java.port-tmp")
    content = text.encode("utf-8")
    with temporary.open("wb") as output:
        output.write(content)
        output.flush()
        os.fsync(output.fileno())
    temporary.replace(destination)
    assert destination.read_bytes() == content, f"Write verification failed: {destination}"
    print(f"Ported and verified {name}")
