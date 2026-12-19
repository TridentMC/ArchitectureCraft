import dataclasses
import json
from pathlib import Path
from objson.objson_types import *
from objson.common_types import *
import bpy


class EnhancedJSONEncoder(json.JSONEncoder):

    def default(self, o):
        if dataclasses.is_dataclass(o):
            return dataclasses.asdict(o)
        return super().default(o)


def serialize_objson(objson: OBJSON, export_path: Path):
    export_path.parent.mkdir(parents=True, exist_ok=True)
    export_path.write_text(
        json.dumps(objson, indent=4, cls=EnhancedJSONEncoder))


def create_objson_from_object(scene_object: bpy.types.Object) -> OBJSON:
    # First create the ModelData object, then we can create the OBJSON object with the shared face data.
    model_data = get_model_data(scene_object)

    # Group all the faces from each part together based on their normal.
    faces = {}
    for part in model_data.parts:
        for face in part.faces:
            key = face.normal
            if key not in faces:
                faces[key] = []
            faces[key].append(face)

    # Sort the faces by their normal
    faces = sorted(faces.items(), key=lambda f: f[0])

    # Remove duplicate vertices from the faces, then sort the vertices by their position.
    for i, (key, n_faces) in enumerate(faces):
        vertices = []
        for face in n_faces:
            for vertex in face.vertices:
                if vertex not in vertices:
                    vertices.append(vertex)
        vertices = sorted(vertices, key=lambda v: v.pos)
        faces[i] = (key, n_faces, vertices)
    # Create the OBJSON faces.
    objson_faces = []
    for (normal, _, verts) in faces:
        # Create the vertices for the face.
        objson_vertices = []
        for vertex in verts:
            objson_vertices.append(
                OBJSONVertex(vertex.pos, vertex.normal, vertex.uv))

        # Create the face.
        face_dir = get_int_direction_from_normal(normal)
        objson_faces.append(OBJSONFace(normal, objson_vertices, face_dir))
    face_normals = [normal for (normal, _, _) in faces]
    vertices = [vertices for (_, _, vertices) in faces]
    # Create the parts and triangles pointing to the new face indices
    parts = []
    for part in model_data.parts:
        triangles = []
        quads = []
        for face in part.faces:
            key = face.normal
            face_index = face_normals.index(key)
            for triangle in face.triangles:
                vertex_0_data = face.vertices[triangle.v0]
                vertex_1_data = face.vertices[triangle.v1]
                vertex_2_data = face.vertices[triangle.v2]
                vertex_0 = vertices[face_index].index(vertex_0_data)
                vertex_1 = vertices[face_index].index(vertex_1_data)
                vertex_2 = vertices[face_index].index(vertex_2_data)
                cull_face = calculate_cull_face(
                    [vertex_0_data.pos, vertex_1_data.pos, vertex_2_data.pos],
                    get_direction_from_normal(face.normal),
                )
                triangles.append(
                    OBJSONTriangle(
                        face_index,
                        cull_face,
                        triangle.texture,
                        [vertex_0, vertex_1, vertex_2],
                    ))
            for quad in face.quads:
                vertex_data = [
                    face.vertices[quad.v0],
                    face.vertices[quad.v1],
                    face.vertices[quad.v2],
                    face.vertices[quad.v3],
                ]
                direction = get_direction_from_normal(face.normal)
                order = canonical_full_face_order([data.pos for data in vertex_data], direction)
                vertex_0_data, vertex_1_data, vertex_2_data, vertex_3_data = [vertex_data[i] for i in order]
                vertex_0 = vertices[face_index].index(vertex_0_data)
                vertex_1 = vertices[face_index].index(vertex_1_data)
                vertex_2 = vertices[face_index].index(vertex_2_data)
                vertex_3 = vertices[face_index].index(vertex_3_data)
                cull_face = calculate_cull_face(
                    [
                        vertex_0_data.pos, vertex_1_data.pos,
                        vertex_2_data.pos, vertex_3_data.pos
                    ],
                    get_direction_from_normal(face.normal),
                )
                quads.append(
                    OBJSONQuad(
                        face_index,
                        cull_face,
                        quad.texture,
                        [vertex_0, vertex_1, vertex_2, vertex_3],
                    ))
        parts.append(OBJSONPart(part.name, part.bounds, triangles, quads))

    # Create the OBJSON object.
    objson = OBJSON(
        model_data.name,
        model_data.bounds,
        objson_faces,
        parts,
    )

    return objson


def get_direction_from_normal(normal: Vec3) -> Direction:
    # Normalize the normal, preventing any division by zero errors
    normalized = Vec3(
        normal.x / abs(normal.x) if normal.x != 0 else 0,
        normal.y / abs(normal.y) if normal.y != 0 else 0,
        normal.z / abs(normal.z) if normal.z != 0 else 0,
    )
    if normalized.y > 0:
        return Direction.UP
    elif normalized.y < 0:
        return Direction.DOWN
    elif normalized.z > 0:
        return Direction.SOUTH
    elif normalized.z < 0:
        return Direction.NORTH
    elif normalized.x > 0:
        return Direction.EAST
    elif normalized.x < 0:
        return Direction.WEST


def get_int_direction_from_normal(normal: Vec3) -> IntDirection:
    dir = get_direction_from_normal(normal)
    if dir == Direction.UP:
        return IntDirection.UP
    elif dir == Direction.DOWN:
        return IntDirection.DOWN
    elif dir == Direction.SOUTH:
        return IntDirection.SOUTH
    elif dir == Direction.NORTH:
        return IntDirection.NORTH
    elif dir == Direction.EAST:
        return IntDirection.EAST
    elif dir == Direction.WEST:
        return IntDirection.WEST
    else:
        return IntDirection.DOWN  # Default to down


# Vanilla's FaceInfo corner order for each direction. Each entry encodes the four corners of a full
# block face as (first_axis_high << 1) | second_axis_high, where the in-plane axes are (X, Z) for Y
# faces, (X, Y) for Z faces, and (Y, Z) for X faces.
FULL_FACE_CORNERS = {
    Direction.DOWN: [0b01, 0b00, 0b10, 0b11],
    Direction.UP: [0b00, 0b01, 0b11, 0b10],
    Direction.NORTH: [0b11, 0b10, 0b00, 0b01],
    Direction.SOUTH: [0b01, 0b00, 0b10, 0b11],
    Direction.WEST: [0b10, 0b00, 0b01, 0b11],
    Direction.EAST: [0b11, 0b01, 0b00, 0b10],
}


def canonical_full_face_order(vertices: List[Vec3],
                              direction: Direction) -> List[int]:
    # Full block faces are emitted in vanilla's corner order because smooth
    # lighting maps per-vertex ambient occlusion and light values by vertex index.
    if len(vertices) != 4 or direction not in FULL_FACE_CORNERS:
        return [0, 1, 2, 3]
    if direction == Direction.UP or direction == Direction.DOWN:
        axis, first, second = 1, 0, 2
    elif direction == Direction.NORTH or direction == Direction.SOUTH:
        axis, first, second = 2, 0, 1
    else:
        axis, first, second = 0, 1, 2
    eps = 1.0e-4
    if any(abs(v[axis] - vertices[0][axis]) > eps for v in vertices[1:]):
        return [0, 1, 2, 3]
    first_coords = [v[first] for v in vertices]
    second_coords = [v[second] for v in vertices]
    if (min(first_coords) > -0.5 + eps or min(second_coords) > -0.5 + eps
            or max(first_coords) < 0.5 - eps or max(second_coords) < 0.5 - eps):
        return [0, 1, 2, 3]
    order = []
    for target in FULL_FACE_CORNERS[direction]:
        matches = [
            i for i in range(4)
            if (((1 if first_coords[i] > 0 else 0) << 1)
                | (1 if second_coords[i] > 0 else 0)) == target
        ]
        if len(matches) != 1:
            return [0, 1, 2, 3]
        order.append(matches[0])
    return order


def calculate_cull_face(vertices: List[Vec3],
                        direction: Direction) -> CullFace:
    # Select the coordinates to use based on the direction
    if direction == Direction.UP or direction == Direction.DOWN:
        coords = [vertices[0][1], vertices[1][1], vertices[2][1]]
    elif direction == Direction.NORTH or direction == Direction.SOUTH:
        coords = [vertices[0][2], vertices[1][2], vertices[2][2]]
    elif direction == Direction.EAST or direction == Direction.WEST:
        coords = [vertices[0][0], vertices[1][0], vertices[2][0]]
    else:
        return CullFace.NONE

    if coords[0] != coords[1] or coords[0] != coords[2]:
        return CullFace.NONE
    if (direction == Direction.NORTH or direction == Direction.WEST
            or direction == Direction.DOWN):
        desired_coord = -0.5
    else:
        desired_coord = 0.5
    if coords[0] != desired_coord:
        return CullFace.NONE
    # The cull face is the same as the direction - we need to convert from our Direction enum to the CullFace enum
    if direction == Direction.UP:
        return CullFace.UP
    elif direction == Direction.DOWN:
        return CullFace.DOWN
    elif direction == Direction.NORTH:
        return CullFace.NORTH
    elif direction == Direction.SOUTH:
        return CullFace.SOUTH
    elif direction == Direction.EAST:
        return CullFace.EAST
    elif direction == Direction.WEST:
        return CullFace.WEST
    return CullFace.NONE


def get_corner_normals(mesh: bpy.types.Mesh):
    # Use the corner normals Blender computes from smooth shading, sharp edges and custom
    # split normals. Vertex normals (BMVert.normal) ignore sharp edges and custom normals.
    if hasattr(mesh, "corner_normals"):
        return [tuple(corner.vector) for corner in mesh.corner_normals]
    mesh.calc_normals_split()
    return [tuple(loop.normal) for loop in mesh.loops]


def get_model_data(scene_object: bpy.types.Object) -> ModelData:
    # Iterate over each child of the object, and create a part for each one.
    parts = []
    for child in scene_object.children:
        part_name = child.name[len(scene_object.name) + 1:]

        # Load the mesh data from the child object.
        mesh = child.to_mesh()
        try:
            uv_layer = mesh.uv_layers.active
            corner_normals = get_corner_normals(mesh)

            # Create the faces for the part.
            faces = []
            for polygon in mesh.polygons:
                loop_indices = list(polygon.loop_indices)

                # Create the vertices
                vertices = []
                for loop_index in loop_indices:
                    loop = mesh.loops[loop_index]
                    vertex = mesh.vertices[loop.vertex_index]

                    # Round the vertex position to the nearest 1/2048th of a block
                    pos = [
                        round(vertex.co.x * 2048) / 2048,
                        round(vertex.co.y * 2048) / 2048,
                        round(vertex.co.z * 2048) / 2048,
                    ]
                    # Round the UVs to the nearest 1/2048th of a block
                    uv = uv_layer.data[loop_index].uv if uv_layer else (0.0, 0.0)
                    uv = [
                        round(uv[0] * 2048) / 2048,
                        round(uv[1] * 2048) / 2048
                    ]
                    normal = corner_normals[loop_index]
                    vertices.append(
                        Vertex(Vec3(*pos), Vec3(*normal), UV(*uv)))

                texture = 0 if polygon.material_index == 0 else 1

                # Create the triangles for the face.
                triangles = []
                quads = []
                if len(vertices) == 3:
                    triangles.append(Triangle(0, 1, 2, texture))
                elif len(vertices) == 4:
                    quads.append(Quad(0, 1, 2, 3, texture))
                else:
                    raise Exception(
                        f'Face on object {scene_object.name} has {len(vertices)} vertices, but only 3 or 4 are supported.'
                    )

                # Create the face.
                faces.append(Face(vertices, triangles, quads, Vec3(*polygon.normal)))
        finally:
            child.to_mesh_clear()

        flat_vertices = [vertex for face in faces for vertex in face.vertices]

        # Calculate the bounds and create the part.
        bounds = [
            min([v.pos.x for v in flat_vertices]),
            min([v.pos.y for v in flat_vertices]),
            min([v.pos.z for v in flat_vertices]),
            max([v.pos.x for v in flat_vertices]),
            max([v.pos.y for v in flat_vertices]),
            max([v.pos.z for v in flat_vertices]),
        ]
        parts.append(Part(part_name, bounds, faces))

    if len(parts) == 0:
        # Display an error with the name of the object
        raise Exception(
            "Object '{}' has no children, so it cannot be exported.".format(
                scene_object.name))

    # Calculate the bounds and create the model data.
    bounds = [
        min([p.bounds[0] for p in parts]),
        min([p.bounds[1] for p in parts]),
        min([p.bounds[2] for p in parts]),
        max([p.bounds[3] for p in parts]),
        max([p.bounds[4] for p in parts]),
        max([p.bounds[5] for p in parts]),
    ]
    return ModelData(scene_object.name, bounds, parts)
