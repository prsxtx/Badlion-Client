import importlib.util, math, unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location('lods', Path(__file__).resolve().parents[1]/'tools/generate-model-lods.py')
lods = importlib.util.module_from_spec(spec); spec.loader.exec_module(lods)

class ModelLodTest(unittest.TestCase):
    def test_dense_mesh_is_reduced_with_bounded_error_and_preserved_bounds(self):
        size = 40
        lines = []
        for y in range(size+1):
            for x in range(size+1): lines.append(f'v {x/size} {y/size} 0')
        for y in range(size+1):
            for x in range(size+1): lines.append(f'vt {x/size} {y/size}')
        for y in range(size):
            for x in range(size):
                a = y*(size+1)+x+1; b=a+1; c=a+size+2; d=c-1
                lines.extend([f'f {a}/{a} {b}/{b} {c}/{c}',f'f {a}/{a} {c}/{c} {d}/{d}'])
        source = ('\n'.join(lines)+'\n').encode()
        encoded, stats = lods.simplify_obj(source, 12, 8)
        self.assertTrue(stats['reduced']); self.assertLess(stats['triangles'], stats['sourceTriangles']//2)
        self.assertLessEqual(stats['maxVertexDisplacement'], stats['bound'])
        points = [list(map(float,line.split()[1:])) for line in encoded.decode().splitlines() if line.startswith('v ')]
        self.assertEqual([min(p[i] for p in points) for i in range(3)],[0,0,0])
        self.assertEqual([max(p[i] for p in points) for i in range(3)],[1,1,0])
        self.assertEqual(encoded, lods.simplify_obj(source,12,8)[0])
    def test_invalid_nonfinite_and_escape_indices_are_rejected(self):
        for source in [b'v nan 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3', b'v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 99']:
            with self.assertRaises(ValueError): lods.simplify_obj(source)

if __name__ == '__main__': unittest.main()
