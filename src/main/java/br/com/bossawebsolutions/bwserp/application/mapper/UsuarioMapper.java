package br.com.bossawebsolutions.bwserp.application.mapper;

import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface UsuarioMapper {

    UsuariosDto.UsuarioView view(Usuario usuario);
}
