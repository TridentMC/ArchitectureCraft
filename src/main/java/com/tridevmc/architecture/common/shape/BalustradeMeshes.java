package com.tridevmc.architecture.common.shape;

import com.tridevmc.architecture.common.ArchitectureMod;
import com.tridevmc.architecture.core.math.IMatrix4Immutable;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.model.mesh.IMesh;
import com.tridevmc.architecture.core.model.mesh.Mesh;
import com.tridevmc.architecture.core.model.mesh.Part;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import com.tridevmc.architecture.core.model.objson.OBJSON;
import net.minecraft.resources.Identifier;

final class BalustradeMeshes {
    private static final IMesh<String, PolygonData> PLAIN = rails("balustrade_plain_parts");
    private static final IMesh<String, PolygonData> FANCY = fancyRails();

    private BalustradeMeshes() {
    }

    static ShapeMeshes.MultipartModel model(BalustradeLayout.Variant variant) {
        var mesh = variant.style() == BalustradeLayout.Style.FANCY ? FANCY : PLAIN;
        return new ShapeMeshes.MultipartModel(mesh, variant.layout().parts(variant.style()));
    }

    private static IMesh<String, PolygonData> rails(String name) {
        return OBJSON.loadMesh(Identifier.fromNamespaceAndPath(ArchitectureMod.MOD_ID, "shape/" + name + ".objson"));
    }

    private static IMesh<String, PolygonData> fancyRails() {
        var rails = rails("balustrade_fancy_parts");
        var newel = OBJSON.loadMesh(EnumShape.BALUSTRADE_FANCY_NEWEL.getAssetLocation());
        var turned = newel.transform(ITrans3.ofImmutable(
                IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 0, 90, 0)), false);
        var mesh = new Mesh.Builder<String, PolygonData>(rails.getName());
        rails.getParts().values().forEach(mesh::addPart);
        return mesh.addPart(newelPart("newel_west", newel)).addPart(newelPart("newel_east", turned)).build();
    }

    private static Part<String, PolygonData> newelPart(String name, IMesh<String, PolygonData> mesh) {
        var part = new Part.Builder<String, PolygonData>().setId(name);
        mesh.getFaces().forEach(part::addFace);
        return part.build();
    }
}
