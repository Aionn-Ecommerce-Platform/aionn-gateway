# -*- coding: utf-8 -*-
"""Generates the controller route inventory used by RouteParityTest.

Usage (from the workspace root that contains services/ and gateway/):
    python generate-route-inventory.py [services_dir] [output_file]

Output format: one line per controller handler: <service>|<HTTP methods>|<full path>
Only handlers served under /api/v1 are listed (internal/admin actuator endpoints are out of scope).
"""
import os
import re
import sys

CLASS_MAPPING = re.compile(r'@RequestMapping\s*\(([^)]*)\)', re.S)
STRING_LITERAL = re.compile(r'"([^"]+)"')
METHOD_ANNOTATION = re.compile(
    r'@(Get|Post|Put|Patch|Delete|Request)Mapping\s*(?:\(([^)]*)\))?', re.S)
SERVICE_BY_DIR = {
    'catalog-service': 'catalog',
    'chat-service': 'chat',
    'identity-service': 'identity',
    'inventory-service': 'inventory',
    'notification-service': 'notification',
    'ordering-service': 'ordering',
    'payment-service': 'payment',
    'promotion-service': 'promotion',
    'recommendation-service': 'recommendation',
    'shipping-service': 'shipping',
}
HTTP_METHOD = {'Get': 'GET', 'Post': 'POST', 'Put': 'PUT', 'Patch': 'PATCH', 'Delete': 'DELETE',
               'Request': 'ANY'}


def literal_path(args):
    if args is None:
        return ''
    m = re.search(r'(?:path|value)\s*=\s*(\{[^}]*\}|"[^"]*")', args)
    source = m.group(1) if m else args
    strings = STRING_LITERAL.findall(source)
    # Only the first path is used by almost every handler; arrays would be listed separately.
    return strings[0] if strings else ''


def join_paths(base, sub):
    base = base.strip()
    sub = sub.strip()
    if not sub:
        return base or '/'
    if sub.startswith('/api/') or sub.startswith('/internal/'):
        return sub
    if not base.startswith('/'):
        base = '/' + base
    return (base.rstrip('/') + '/' + sub.lstrip('/')).replace('//', '/')


def parse_controller(path, service):
    text = open(path, encoding='utf-8').read()
    class_pos = text.find('public class')
    if class_pos < 0:
        return []
    head = text[:class_pos]
    class_match = None
    for m in CLASS_MAPPING.finditer(head):
        class_match = m
    base = literal_path(class_match.group(1)) if class_match else ''
    if base.startswith('http'):
        return []
    routes = []
    for m in METHOD_ANNOTATION.finditer(text, class_pos):
        # Skip annotations that belong to the class-level Javadoc/field area? Methods follow the class line.
        kind = m.group(1)
        sub = literal_path(m.group(2))
        full = join_paths(base, sub)
        if not full.startswith('/api/'):
            continue
        routes.append('%s|%s|%s' % (service, HTTP_METHOD[kind], full))
    return routes


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    workspace = os.path.abspath(os.path.join(here, '..', '..'))
    services_dir = sys.argv[1] if len(sys.argv) > 1 else os.path.join(workspace, 'services')
    out_file = sys.argv[2] if len(sys.argv) > 2 else os.path.join(
        here, '..', 'src', 'test', 'resources', 'route-parity', 'controller-routes.txt')
    lines = []
    for dirname, service in sorted(SERVICE_BY_DIR.items()):
        root = os.path.join(services_dir, dirname, 'src', 'main', 'java')
        if not os.path.isdir(root):
            continue
        for dirpath, _, files in os.walk(root):
            for name in sorted(files):
                if name.endswith('Controller.java'):
                    lines.extend(parse_controller(os.path.join(dirpath, name), service))
    lines = sorted(set(lines))
    os.makedirs(os.path.dirname(out_file), exist_ok=True)
    with open(out_file, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(lines) + '\n')
    print('wrote %d routes to %s' % (len(lines), out_file))


if __name__ == '__main__':
    main()
