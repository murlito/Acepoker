#!/usr/bin/env python3
"""
Генератор QR-кодов для игральных карт
Создает 52 QR-кода (по одному на каждую карту)
"""

import qrcode
import os
from pathlib import Path

# Масти и ранги
SUITS = ['S', 'H', 'D', 'C']  # Spades, Hearts, Diamonds, Clubs
SUIT_SYMBOLS = {'S': '♠', 'H': '♥', 'D': '♦', 'C': '♣'}
RANKS = ['A', '2', '3', '4', '5', '6', '7', '8', '9', '10', 'J', 'Q', 'K']

def generate_qr_codes():
    """Генерирует QR-коды для всех 52 карт"""
    
    # Создаем директорию для QR-кодов
    output_dir = Path('qr_codes')
    output_dir.mkdir(exist_ok=True)
    
    print("🎴 Генерация QR-кодов для игральных карт...")
    print(f"📁 Выходная папка: {output_dir}")
    print()
    
    card_count = 0
    
    for suit in SUITS:
        for rank in RANKS:
            # Формируем название карты (например: "A♠", "K♥")
            card_name = f"{rank}{SUIT_SYMBOLS[suit]}"
            
            # Формируем данные для QR-кода (например: "AS", "KH")
            qr_data = f"{rank}{suit}"
            
            # Создаем QR-код
            qr = qrcode.QRCode(
                version=1,  # Минимальный размер (21x21 модулей)
                error_correction=qrcode.constants.ERROR_CORRECT_H,  # Высокая коррекция ошибок (30%)
                box_size=10,  # Размер одного модуля в пикселях
                border=2,  # Белая рамка (минимум 4 модуля по стандарту, но 2 достаточно)
            )
            
            qr.add_data(qr_data)
            qr.make(fit=True)
            
            # Создаем изображение
            img = qr.make_image(fill_color="black", back_color="white")
            
            # Сохраняем с именем файла (например: "AS.png", "KH.png")
            filename = f"{qr_data}.png"
            filepath = output_dir / filename
            img.save(filepath)
            
            card_count += 1
            print(f"✅ {card_count}/52: {card_name:4s} → {filename}")
    
    print()
    print(f"🎉 Готово! Создано {card_count} QR-кодов")
    print(f"📂 Файлы сохранены в: {output_dir.absolute()}")
    print()
    print("📝 Инструкции:")
    print("1. Распечатайте QR-коды на обычном принтере (черно-белый)")
    print("2. Рекомендуемый размер: 2x2 см на карту")
    print("3. QR-коды можно наклеить на игральные карты")

if __name__ == '__main__':
    generate_qr_codes()
