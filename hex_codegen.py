import os
import re

def process_project(base_dir, project_name):
    # Find all java files containing @Entity
    entity_files = []
    for root, dirs, files in os.walk(base_dir):
        if 'infrastructure' in root or 'domain' in root:
            continue
        for file in files:
            if file.endswith('.java'):
                path = os.path.join(root, file)
                with open(path, 'r') as f:
                    content = f.read()
                    if '@Entity' in content:
                        entity_files.append((path, content))

    for path, content in entity_files:
        print(f"Processing {path}...")
        
        # Extract package name
        pkg_match = re.search(r'package\s+([^;]+);', content)
        if not pkg_match:
            continue
        orig_pkg = pkg_match.group(1)
        
        # Base package
        # Assuming something like com.alico.loanservice.entity
        base_pkg = orig_pkg.replace('.entity', '').replace('.model', '').replace('.oidc', '')
        
        # Extract class name
        class_match = re.search(r'public\s+class\s+(\w+)', content)
        if not class_match:
            continue
        orig_class_name = class_match.group(1)
        
        domain_name = orig_class_name.replace('Entity', '')
        jpa_name = domain_name + 'JpaEntity'
        
        # Directories
        src_main_java = os.path.join(base_dir, 'src', 'main', 'java')
        base_path = os.path.join(src_main_java, *base_pkg.split('.'))
        
        domain_model_dir = os.path.join(base_path, 'domain', 'model')
        domain_port_dir = os.path.join(base_path, 'domain', 'port', 'out')
        infra_entity_dir = os.path.join(base_path, 'infrastructure', 'adapter', 'persistence', 'entity')
        infra_mapper_dir = os.path.join(base_path, 'infrastructure', 'adapter', 'persistence', 'mapper')
        infra_repo_dir = os.path.join(base_path, 'infrastructure', 'adapter', 'persistence', 'repository')
        infra_adapter_dir = os.path.join(base_path, 'infrastructure', 'adapter', 'persistence', 'adapter')
        
        for d in [domain_model_dir, domain_port_dir, infra_entity_dir, infra_mapper_dir, infra_repo_dir, infra_adapter_dir]:
            os.makedirs(d, exist_ok=True)
            
        # 1. Write JpaEntity
        jpa_content = content.replace(orig_pkg, f'{base_pkg}.infrastructure.adapter.persistence.entity')
        jpa_content = jpa_content.replace(f'public class {orig_class_name}', f'public class {jpa_name}')
        jpa_path = os.path.join(infra_entity_dir, f'{jpa_name}.java')
        with open(jpa_path, 'w') as f:
            f.write(jpa_content)
            
        # 2. Write Domain Model
        # Strip JPA annotations
        domain_content = content.replace(orig_pkg, f'{base_pkg}.domain.model')
        domain_content = domain_content.replace(f'public class {orig_class_name}', f'public class {domain_name}')
        domain_content = re.sub(r'@Entity\s*', '', domain_content)
        domain_content = re.sub(r'@Table[^\n]*\n', '', domain_content)
        domain_content = re.sub(r'@Id\s*', '', domain_content)
        domain_content = re.sub(r'@GeneratedValue[^\n]*\n', '', domain_content)
        domain_content = re.sub(r'@Column[^\n]*\n', '', domain_content)
        domain_content = re.sub(r'@Lob\s*', '', domain_content)
        domain_content = re.sub(r'@OneToMany[^\n]*\n', '', domain_content)
        domain_content = re.sub(r'@ManyToOne[^\n]*\n', '', domain_content)
        domain_content = re.sub(r'@JoinColumn[^\n]*\n', '', domain_content)
        domain_content = re.sub(r'@JsonIgnore[^\n]*\n', '', domain_content)
        domain_content = re.sub(r'@PrePersist\s*', '', domain_content)
        domain_content = re.sub(r'import\s+jakarta\.persistence\.[^;]+;\n', '', domain_content)
        
        domain_path = os.path.join(domain_model_dir, f'{domain_name}.java')
        with open(domain_path, 'w') as f:
            f.write(domain_content)
            
        # 3. Write Port
        port_content = f"""package {base_pkg}.domain.port.out;

import {base_pkg}.domain.model.{domain_name};

public interface {domain_name}RepositoryPort {{
    {domain_name} save({domain_name} domain);
    java.util.Optional<{domain_name}> findById(Long id);
    void deleteById(Long id);
}}
"""
        with open(os.path.join(domain_port_dir, f'{domain_name}RepositoryPort.java'), 'w') as f:
            f.write(port_content)
            
        # 4. Write Spring Data Repo
        repo_content = f"""package {base_pkg}.infrastructure.adapter.persistence.repository;

import {base_pkg}.infrastructure.adapter.persistence.entity.{jpa_name};
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringData{domain_name}Repository extends JpaRepository<{jpa_name}, Long> {{
}}
"""
        with open(os.path.join(infra_repo_dir, f'SpringData{domain_name}Repository.java'), 'w') as f:
            f.write(repo_content)
            
        # 5. Write MapStruct Mapper
        mapper_content = f"""package {base_pkg}.infrastructure.adapter.persistence.mapper;

import {base_pkg}.domain.model.{domain_name};
import {base_pkg}.infrastructure.adapter.persistence.entity.{jpa_name};
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface {domain_name}Mapper {{
    {domain_name} toDomain({jpa_name} entity);
    {jpa_name} toEntity({domain_name} domain);
}}
"""
        with open(os.path.join(infra_mapper_dir, f'{domain_name}Mapper.java'), 'w') as f:
            f.write(mapper_content)
            
        # 6. Write Persistence Adapter
        adapter_content = f"""package {base_pkg}.infrastructure.adapter.persistence.adapter;

import {base_pkg}.domain.model.{domain_name};
import {base_pkg}.domain.port.out.{domain_name}RepositoryPort;
import {base_pkg}.infrastructure.adapter.persistence.entity.{jpa_name};
import {base_pkg}.infrastructure.adapter.persistence.mapper.{domain_name}Mapper;
import {base_pkg}.infrastructure.adapter.persistence.repository.SpringData{domain_name}Repository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class {domain_name}PersistenceAdapter implements {domain_name}RepositoryPort {{

    private final SpringData{domain_name}Repository repository;
    private final {domain_name}Mapper mapper;

    @Override
    public {domain_name} save({domain_name} domain) {{
        {jpa_name} entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }}

    @Override
    public Optional<{domain_name}> findById(Long id) {{
        return repository.findById(id).map(mapper::toDomain);
    }}

    @Override
    public void deleteById(Long id) {{
        repository.deleteById(id);
    }}
}}
"""
        with open(os.path.join(infra_adapter_dir, f'{domain_name}PersistenceAdapter.java'), 'w') as f:
            f.write(adapter_content)
            
        # Remove original file
        os.remove(path)

process_project('Bank-Wide-Services', 'Bank-Wide-Services')
process_project('Loan-Payment-Service', 'Loan-Payment-Service')
process_project('Loan-Service', 'Loan-Service')
