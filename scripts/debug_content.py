#!/usr/bin/env python3
"""Debug script to inspect content.json providers before validation."""
import json
import sys
from pathlib import Path

def debug_content_json(path: str):
    with open(path, 'r', encoding='utf-8') as f:
        data = json.load(f)
    
    print(f"=== DEBUG content.json ===")
    print(f"Schema: {data.get('schema')}")
    print(f"Revision: {data.get('revision')}")
    print(f"Min core: {data.get('min_core')}")
    
    modules = data.get('modules', {})
    print(f"Modules: {list(modules.keys())}")
    
    if 'providers' in modules:
        prov = modules['providers']
        print(f"\nProviders module:")
        print(f"  Schema: {prov.get('schema')}")
        print(f"  Version: {prov.get('version')}")
        print(f"  Discovery: {prov.get('discovery')}")
        print(f"  Routing: {prov.get('routing')}")
        
        providers_list = prov.get('providers', [])
        print(f"  Providers count: {len(providers_list)}")
        
        for i, p in enumerate(providers_list):
            print(f"\n  Provider {i+1}:")
            print(f"    id: {p.get('id')}")
            print(f"    name: {p.get('name')}")
            print(f"    type: {p.get('type')}")
            print(f"    endpoint: {p.get('endpoint')}")
            print(f"    authType: {p.get('authType')}")
            print(f"    authHeader: {p.get('authHeader')}")
            print(f"    modelsEndpoint: {p.get('modelsEndpoint', 'NOT SET')}")
            print(f"    defaultModel: '{p.get('defaultModel', 'NOT SET')}' (len={len(p.get('defaultModel', '').encode())})")
            print(f"    enabled: {p.get('enabled')}")
            print(f"    priority: {p.get('priority')}")
            print(f"    metadata: {p.get('metadata', 'NOT SET')}")
            
            # Validate defaultModel
            dm = p.get('defaultModel', '')
            if not dm:
                print(f"    >>> WARNING: defaultModel is EMPTY!")
            elif len(dm.encode()) < 1 or len(dm.encode()) > 120:
                print(f"    >>> WARNING: defaultModel length {len(dm.encode())} out of range [1,120]!")
            if '\0' in dm:
                print(f"    >>> WARNING: defaultModel contains null byte!")
    
    print(f"\n=== END DEBUG ===")

if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("Usage: python3 debug_content.py <path/to/content.json>")
        sys.exit(1)
    debug_content_json(sys.argv[1])
