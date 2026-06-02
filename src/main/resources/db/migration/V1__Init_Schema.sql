CREATE TABLE tb_image_metadata (
   id UUID PRIMARY KEY,
   client_id UUID NOT NULL,
   file_name VARCHAR(255) NOT NULL,
   bucket_name VARCHAR(100) NOT NULL,
   file_path VARCHAR(500) NOT NULL,
   content_type VARCHAR(100),
   file_size BIGINT,
   ai_result TEXT,
   created_at TIMESTAMP WITH TIME ZONE NOT NULL,
   updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_image_metadata_client_id ON tb_image_metadata(client_id);
